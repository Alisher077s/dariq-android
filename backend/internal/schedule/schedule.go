package schedule

import (
	"context"
	"errors"
	"net/http"
	"sort"
	"strconv"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
)

var (
	ErrInvalid         = errors.New("invalid schedule")
	ErrNotFound        = errors.New("schedule not found")
	ErrConflict        = errors.New("schedule conflict")
	ErrConsentRequired = errors.New("sync consent required")
)

// Payload matches the agreed sync contract in docs/team-plan/CONTRACT.md.
// Weekdays use ISO-8601 numbering: 1 (Monday) through 7 (Sunday).
type Payload struct {
	MedicineID string  `json:"medicineId"`
	DosageText string  `json:"dosageText"`
	Hour       int     `json:"hour"`
	Minute     int     `json:"minute"`
	Weekdays   []int   `json:"weekdays"`
	StartDate  string  `json:"startDate"`
	EndDate    *string `json:"endDate"`
	Enabled    bool    `json:"enabled"`
	ZoneID     string  `json:"zoneId"`
}

// Schedule is the public API representation of a user-owned medication schedule.
type Schedule struct {
	ID         string    `json:"id"`
	MedicineID string    `json:"medicineId"`
	DosageText string    `json:"dosageText"`
	Hour       int       `json:"hour"`
	Minute     int       `json:"minute"`
	Weekdays   []int     `json:"weekdays"`
	StartDate  string    `json:"startDate"`
	EndDate    *string   `json:"endDate"`
	Enabled    bool      `json:"enabled"`
	ZoneID     string    `json:"zoneId"`
	Version    int64     `json:"version"`
	UpdatedAt  time.Time `json:"updatedAt"`
}

// Validate normalizes and verifies all schedule fields and date/time boundaries.
func Validate(p Payload) (Payload, error) {
	medID, err := httputil.ValidateUUID(p.MedicineID)
	if err != nil {
		return p, ErrInvalid
	}
	p.MedicineID = medID

	p.DosageText = strings.TrimSpace(p.DosageText)
	if p.DosageText == "" || utf8.RuneCountInString(p.DosageText) > 200 {
		return p, ErrInvalid
	}
	if p.Hour < 0 || p.Hour > 23 || p.Minute < 0 || p.Minute > 59 {
		return p, ErrInvalid
	}
	if len(p.Weekdays) == 0 || len(p.Weekdays) > 7 {
		return p, ErrInvalid
	}
	seen := make(map[int]bool, len(p.Weekdays))
	days := make([]int, 0, len(p.Weekdays))
	for _, d := range p.Weekdays {
		if d < 1 || d > 7 {
			return p, ErrInvalid
		}
		if !seen[d] {
			seen[d] = true
			days = append(days, d)
		}
	}
	sort.Ints(days)
	p.Weekdays = days

	start, err := time.Parse("2006-01-02", strings.TrimSpace(p.StartDate))
	if err != nil {
		return p, ErrInvalid
	}
	p.StartDate = start.Format("2006-01-02")

	if p.EndDate != nil {
		raw := strings.TrimSpace(*p.EndDate)
		if raw == "" {
			p.EndDate = nil
		} else {
			end, err := time.Parse("2006-01-02", raw)
			if err != nil || end.Before(start) {
				return p, ErrInvalid
			}
			formatted := end.Format("2006-01-02")
			p.EndDate = &formatted
		}
	}

	p.ZoneID = strings.TrimSpace(p.ZoneID)
	if p.ZoneID == "" || len(p.ZoneID) > 64 {
		return p, ErrInvalid
	}
	if _, err := time.LoadLocation(p.ZoneID); err != nil {
		return p, ErrInvalid
	}
	return p, nil
}

// Service abstracts persistence for schedule REST endpoints.
type Service interface {
	ListSchedules(ctx context.Context, userID string) ([]Schedule, error)
	CreateSchedule(ctx context.Context, userID, id string, p Payload) (Schedule, error)
	UpdateSchedule(ctx context.Context, userID, id string, baseVersion int64, p Payload) (Schedule, error)
	DeleteSchedule(ctx context.Context, userID, id string, baseVersion int64) error
}

type createRequest struct {
	ID         string  `json:"id,omitempty"`
	MedicineID string  `json:"medicineId"`
	DosageText string  `json:"dosageText"`
	Hour       int     `json:"hour"`
	Minute     int     `json:"minute"`
	Weekdays   []int   `json:"weekdays"`
	StartDate  string  `json:"startDate"`
	EndDate    *string `json:"endDate"`
	Enabled    *bool   `json:"enabled,omitempty"`
	ZoneID     string  `json:"zoneId"`
}

type patchRequest struct {
	Version    int64   `json:"version"`
	MedicineID string  `json:"medicineId"`
	DosageText string  `json:"dosageText"`
	Hour       int     `json:"hour"`
	Minute     int     `json:"minute"`
	Weekdays   []int   `json:"weekdays"`
	StartDate  string  `json:"startDate"`
	EndDate    *string `json:"endDate"`
	Enabled    bool    `json:"enabled"`
	ZoneID     string  `json:"zoneId"`
}

// Handler serves REST routes for medication schedules.
type Handler struct {
	Service Service
}

func writeErr(w http.ResponseWriter, err error) {
	switch {
	case errors.Is(err, ErrInvalid), errors.Is(err, httputil.ErrInvalidUUID):
		httputil.Fail(w, http.StatusBadRequest, "invalid input", "INVALID_INPUT")
	case errors.Is(err, ErrConsentRequired):
		httputil.Fail(w, http.StatusForbidden, "cloud sync consent required", "CONSENT_REQUIRED")
	case errors.Is(err, ErrNotFound):
		httputil.Fail(w, http.StatusNotFound, "not found", "NOT_FOUND")
	case errors.Is(err, ErrConflict):
		httputil.Fail(w, http.StatusConflict, "conflict", "CONFLICT")
	default:
		httputil.Fail(w, http.StatusInternalServerError, "internal error", "INTERNAL_ERROR")
	}
}

func (h *Handler) List(w http.ResponseWriter, r *http.Request, userID string) {
	items, err := h.Service.ListSchedules(r.Context(), userID)
	if err != nil {
		writeErr(w, err)
		return
	}
	if items == nil {
		items = []Schedule{}
	}
	httputil.Reply(w, http.StatusOK, map[string]any{"schedules": items})
}

func (h *Handler) Create(w http.ResponseWriter, r *http.Request, userID string) {
	var in createRequest
	if !httputil.DecodeStrict(w, r, 16<<10, &in) {
		return
	}
	id := in.ID
	var err error
	if id == "" {
		id, err = httputil.NewUUID()
	} else {
		id, err = httputil.ValidateUUID(id)
	}
	if err != nil {
		writeErr(w, err)
		return
	}
	enabled := true
	if in.Enabled != nil {
		enabled = *in.Enabled
	}
	p, err := Validate(Payload{
		MedicineID: in.MedicineID,
		DosageText: in.DosageText,
		Hour:       in.Hour,
		Minute:     in.Minute,
		Weekdays:   in.Weekdays,
		StartDate:  in.StartDate,
		EndDate:    in.EndDate,
		Enabled:    enabled,
		ZoneID:     in.ZoneID,
	})
	if err != nil {
		writeErr(w, err)
		return
	}
	created, err := h.Service.CreateSchedule(r.Context(), userID, id, p)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusCreated, created)
}

func (h *Handler) Patch(w http.ResponseWriter, r *http.Request, userID string) {
	id, err := httputil.ValidateUUID(r.PathValue("id"))
	if err != nil {
		writeErr(w, err)
		return
	}
	var in patchRequest
	if !httputil.DecodeStrict(w, r, 16<<10, &in) {
		return
	}
	if in.Version < 1 {
		httputil.Fail(w, http.StatusBadRequest, "version must be >= 1", "INVALID_INPUT")
		return
	}
	p, err := Validate(Payload{
		MedicineID: in.MedicineID,
		DosageText: in.DosageText,
		Hour:       in.Hour,
		Minute:     in.Minute,
		Weekdays:   in.Weekdays,
		StartDate:  in.StartDate,
		EndDate:    in.EndDate,
		Enabled:    in.Enabled,
		ZoneID:     in.ZoneID,
	})
	if err != nil {
		writeErr(w, err)
		return
	}
	updated, err := h.Service.UpdateSchedule(r.Context(), userID, id, in.Version, p)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, updated)
}

func (h *Handler) Delete(w http.ResponseWriter, r *http.Request, userID string) {
	id, err := httputil.ValidateUUID(r.PathValue("id"))
	if err != nil {
		writeErr(w, err)
		return
	}
	var version int64
	if raw := r.URL.Query().Get("version"); raw != "" {
		v, err := strconv.ParseInt(raw, 10, 64)
		if err != nil || v < 1 {
			httputil.Fail(w, http.StatusBadRequest, "invalid version", "INVALID_INPUT")
			return
		}
		version = v
	}
	if err := h.Service.DeleteSchedule(r.Context(), userID, id, version); err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, map[string]bool{"ok": true})
}
