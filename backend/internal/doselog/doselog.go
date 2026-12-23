package doselog

import (
	"context"
	"errors"
	"net/http"
	"strconv"
	"strings"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
)

var (
	ErrInvalid         = errors.New("invalid dose log")
	ErrNotFound        = errors.New("dose log not found")
	ErrConflict        = errors.New("dose log conflict")
	ErrConsentRequired = errors.New("sync consent required")
)

// ValidStatuses defines the canonical dose log statuses exchanged over the API.
// Android maps "Принято" -> "taken", "Пропущено" -> "skipped".
var ValidStatuses = map[string]bool{
	"taken":   true,
	"skipped": true,
	"missed":  true,
}

// Payload holds the sync payload for a dose log event.
type Payload struct {
	ScheduleID    string  `json:"scheduleId"`
	ScheduledAt   string  `json:"scheduledAt"`
	ActualTakenAt *string `json:"actualTakenAt,omitempty"`
	Status        string  `json:"status"`
}

// DoseLog is the public API representation of a recorded dose event.
type DoseLog struct {
	ID            string     `json:"id"`
	ScheduleID    string     `json:"scheduleId"`
	ScheduledAt   time.Time  `json:"scheduledAt"`
	ActualTakenAt *time.Time `json:"actualTakenAt,omitempty"`
	Status        string     `json:"status"`
	Version       int64      `json:"version"`
	UpdatedAt     time.Time  `json:"updatedAt"`
}

// Filter scopes dose log list queries by owner, optional schedule, and date range.
type Filter struct {
	ScheduleID string
	From       *time.Time
	To         *time.Time
	Limit      int
	Offset     int
}

// Parsed holds validated and parsed timestamps for persistence.
type Parsed struct {
	ScheduleID    string
	ScheduledAt   time.Time
	ActualTakenAt *time.Time
	Status        string
}

// Validate parses and checks a dose log payload.
func Validate(p Payload) (Parsed, error) {
	schedID, err := httputil.ValidateUUID(p.ScheduleID)
	if err != nil {
		return Parsed{}, ErrInvalid
	}
	scheduledAt, err := time.Parse(time.RFC3339, strings.TrimSpace(p.ScheduledAt))
	if err != nil {
		return Parsed{}, ErrInvalid
	}
	status := strings.ToLower(strings.TrimSpace(p.Status))
	if !ValidStatuses[status] {
		return Parsed{}, ErrInvalid
	}
	var actual *time.Time
	if p.ActualTakenAt != nil && strings.TrimSpace(*p.ActualTakenAt) != "" {
		t, err := time.Parse(time.RFC3339, strings.TrimSpace(*p.ActualTakenAt))
		if err != nil {
			return Parsed{}, ErrInvalid
		}
		u := t.UTC()
		actual = &u
	}
	return Parsed{
		ScheduleID:    schedID,
		ScheduledAt:   scheduledAt.UTC(),
		ActualTakenAt: actual,
		Status:        status,
	}, nil
}

// Service abstracts persistence for dose log endpoints.
type Service interface {
	ListDoseLogs(ctx context.Context, userID string, f Filter) ([]DoseLog, bool, error)
	RecordDoseLog(ctx context.Context, userID, id string, p Parsed) (DoseLog, error)
}

type createRequest struct {
	ID            string  `json:"id,omitempty"`
	ScheduleID    string  `json:"scheduleId"`
	ScheduledAt   string  `json:"scheduledAt"`
	ActualTakenAt *string `json:"actualTakenAt,omitempty"`
	Status        string  `json:"status"`
}

// Handler serves REST routes for dose logs.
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
	q := r.URL.Query()
	f := Filter{Limit: 50, Offset: 0}
	if raw := q.Get("scheduleId"); raw != "" {
		id, err := httputil.ValidateUUID(raw)
		if err != nil {
			writeErr(w, err)
			return
		}
		f.ScheduleID = id
	}
	if raw := q.Get("from"); raw != "" {
		t, err := time.Parse(time.RFC3339, raw)
		if err != nil {
			httputil.Fail(w, http.StatusBadRequest, "invalid from timestamp", "INVALID_INPUT")
			return
		}
		u := t.UTC()
		f.From = &u
	}
	if raw := q.Get("to"); raw != "" {
		t, err := time.Parse(time.RFC3339, raw)
		if err != nil {
			httputil.Fail(w, http.StatusBadRequest, "invalid to timestamp", "INVALID_INPUT")
			return
		}
		u := t.UTC()
		f.To = &u
	}
	if f.From != nil && f.To != nil && f.To.Before(*f.From) {
		httputil.Fail(w, http.StatusBadRequest, "to must be >= from", "INVALID_INPUT")
		return
	}
	if raw := q.Get("limit"); raw != "" {
		n, err := strconv.Atoi(raw)
		if err != nil || n < 1 || n > 200 {
			httputil.Fail(w, http.StatusBadRequest, "invalid limit", "INVALID_INPUT")
			return
		}
		f.Limit = n
	}
	if raw := q.Get("offset"); raw != "" {
		n, err := strconv.Atoi(raw)
		if err != nil || n < 0 || n > 100000 {
			httputil.Fail(w, http.StatusBadRequest, "invalid offset", "INVALID_INPUT")
			return
		}
		f.Offset = n
	}
	items, hasMore, err := h.Service.ListDoseLogs(r.Context(), userID, f)
	if err != nil {
		writeErr(w, err)
		return
	}
	if items == nil {
		items = []DoseLog{}
	}
	httputil.Reply(w, http.StatusOK, map[string]any{
		"doseLogs":   items,
		"nextOffset": f.Offset + len(items),
		"hasMore":    hasMore,
	})
}

func (h *Handler) Create(w http.ResponseWriter, r *http.Request, userID string) {
	var in createRequest
	if !httputil.DecodeStrict(w, r, 8<<10, &in) {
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
	parsed, err := Validate(Payload{
		ScheduleID:    in.ScheduleID,
		ScheduledAt:   in.ScheduledAt,
		ActualTakenAt: in.ActualTakenAt,
		Status:        in.Status,
	})
	if err != nil {
		writeErr(w, err)
		return
	}
	created, err := h.Service.RecordDoseLog(r.Context(), userID, id, parsed)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, created)
}
