package medicine

import (
	"context"
	"errors"
	"net/http"
	"strconv"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
)

var (
	ErrInvalid         = errors.New("invalid medicine")
	ErrNotFound        = errors.New("medicine not found")
	ErrConflict        = errors.New("medicine conflict")
	ErrConsentRequired = errors.New("sync consent required")
)

// Payload holds personal medicine snapshot fields.
// Sensitive text fields are encrypted at rest in PostgreSQL.
type Payload struct {
	SourceMedicineID       string `json:"sourceMedicineId,omitempty"`
	Source                 string `json:"source,omitempty"`
	Name                   string `json:"name"`
	Generic                string `json:"generic,omitempty"`
	Manufacturer           string `json:"manufacturer,omitempty"`
	Form                   string `json:"form,omitempty"`
	RegistrationNumber     string `json:"registrationNumber,omitempty"`
	Country                string `json:"country,omitempty"`
	RegistrationExpiryDate string `json:"registrationExpiryDate,omitempty"`
	RegistrationStatus     string `json:"registrationStatus,omitempty"`
	Ingredients            string `json:"ingredients,omitempty"`
	Indications            string `json:"indications,omitempty"`
	Warnings               string `json:"warnings,omitempty"`
	Contraindications      string `json:"contraindications,omitempty"`
}

// Medicine is the public API representation of a user-owned medicine snapshot.
type Medicine struct {
	ID                     string    `json:"id"`
	SourceMedicineID       string    `json:"sourceMedicineId,omitempty"`
	Source                 string    `json:"source,omitempty"`
	Name                   string    `json:"name"`
	Generic                string    `json:"generic,omitempty"`
	Manufacturer           string    `json:"manufacturer,omitempty"`
	Form                   string    `json:"form,omitempty"`
	RegistrationNumber     string    `json:"registrationNumber,omitempty"`
	Country                string    `json:"country,omitempty"`
	RegistrationExpiryDate string    `json:"registrationExpiryDate,omitempty"`
	RegistrationStatus     string    `json:"registrationStatus,omitempty"`
	Ingredients            string    `json:"ingredients,omitempty"`
	Indications            string    `json:"indications,omitempty"`
	Warnings               string    `json:"warnings,omitempty"`
	Contraindications      string    `json:"contraindications,omitempty"`
	Version                int64     `json:"version"`
	UpdatedAt              time.Time `json:"updatedAt"`
}

// Validate normalizes and validates a personal medicine payload without inventing medical text.
func Validate(p Payload) (Payload, error) {
	p.SourceMedicineID = strings.TrimSpace(p.SourceMedicineID)
	p.Source = strings.TrimSpace(p.Source)
	if p.Source == "" {
		p.Source = "OPEN_FDA"
	}
	if p.Source != "OPEN_FDA" && p.Source != "KAZAKHSTAN_REGISTER" {
		return p, ErrInvalid
	}
	p.Name = strings.TrimSpace(p.Name)
	p.Generic = strings.TrimSpace(p.Generic)
	p.Manufacturer = strings.TrimSpace(p.Manufacturer)
	p.Form = strings.TrimSpace(p.Form)
	p.RegistrationNumber = strings.TrimSpace(p.RegistrationNumber)
	p.Country = strings.TrimSpace(p.Country)
	p.RegistrationExpiryDate = strings.TrimSpace(p.RegistrationExpiryDate)
	p.RegistrationStatus = strings.TrimSpace(p.RegistrationStatus)
	p.Ingredients = strings.TrimSpace(p.Ingredients)
	p.Indications = strings.TrimSpace(p.Indications)
	p.Warnings = strings.TrimSpace(p.Warnings)
	p.Contraindications = strings.TrimSpace(p.Contraindications)

	if p.Name == "" || utf8.RuneCountInString(p.Name) > 200 {
		return p, ErrInvalid
	}
	if len(p.SourceMedicineID) > 128 {
		return p, ErrInvalid
	}
	limits := []struct {
		val string
		max int
	}{
		{p.Generic, 300},
		{p.Manufacturer, 300},
		{p.Form, 300},
		{p.RegistrationNumber, 200},
		{p.Country, 120},
		{p.RegistrationExpiryDate, 40},
		{p.RegistrationStatus, 200},
		{p.Ingredients, 4000},
		{p.Indications, 8000},
		{p.Warnings, 8000},
		{p.Contraindications, 8000},
	}
	for _, f := range limits {
		if utf8.RuneCountInString(f.val) > f.max {
			return p, ErrInvalid
		}
	}
	return p, nil
}

// Service abstracts persistence for personal medicine endpoints.
type Service interface {
	ListMedicines(ctx context.Context, userID string, limit, offset int) ([]Medicine, bool, error)
	GetMedicine(ctx context.Context, userID, id string) (Medicine, error)
	CreateMedicine(ctx context.Context, userID, id string, p Payload) (Medicine, error)
	DeleteMedicine(ctx context.Context, userID, id string, version int64) error
}

type createRequest struct {
	ID                     string `json:"id,omitempty"`
	SourceMedicineID       string `json:"sourceMedicineId,omitempty"`
	Source                 string `json:"source,omitempty"`
	Name                   string `json:"name"`
	Generic                string `json:"generic,omitempty"`
	Manufacturer           string `json:"manufacturer,omitempty"`
	Form                   string `json:"form,omitempty"`
	RegistrationNumber     string `json:"registrationNumber,omitempty"`
	Country                string `json:"country,omitempty"`
	RegistrationExpiryDate string `json:"registrationExpiryDate,omitempty"`
	RegistrationStatus     string `json:"registrationStatus,omitempty"`
	Ingredients            string `json:"ingredients,omitempty"`
	Indications            string `json:"indications,omitempty"`
	Warnings               string `json:"warnings,omitempty"`
	Contraindications      string `json:"contraindications,omitempty"`
}

// Handler serves REST routes for personal medicine records.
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
	limit, offset := 50, 0
	if raw := r.URL.Query().Get("limit"); raw != "" {
		n, err := strconv.Atoi(raw)
		if err != nil || n < 1 || n > 100 {
			httputil.Fail(w, http.StatusBadRequest, "invalid limit", "INVALID_INPUT")
			return
		}
		limit = n
	}
	if raw := r.URL.Query().Get("offset"); raw != "" {
		n, err := strconv.Atoi(raw)
		if err != nil || n < 0 || n > 100000 {
			httputil.Fail(w, http.StatusBadRequest, "invalid offset", "INVALID_INPUT")
			return
		}
		offset = n
	}
	items, hasMore, err := h.Service.ListMedicines(r.Context(), userID, limit, offset)
	if err != nil {
		writeErr(w, err)
		return
	}
	if items == nil {
		items = []Medicine{}
	}
	httputil.Reply(w, http.StatusOK, map[string]any{
		"medicines":  items,
		"nextOffset": offset + len(items),
		"hasMore":    hasMore,
	})
}

func (h *Handler) Get(w http.ResponseWriter, r *http.Request, userID string) {
	id, err := httputil.ValidateUUID(r.PathValue("id"))
	if err != nil {
		writeErr(w, err)
		return
	}
	item, err := h.Service.GetMedicine(r.Context(), userID, id)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, item)
}

func (h *Handler) Create(w http.ResponseWriter, r *http.Request, userID string) {
	var in createRequest
	if !httputil.DecodeStrict(w, r, 64<<10, &in) {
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
	p, err := Validate(Payload{
		SourceMedicineID:       in.SourceMedicineID,
		Source:                 in.Source,
		Name:                   in.Name,
		Generic:                in.Generic,
		Manufacturer:           in.Manufacturer,
		Form:                   in.Form,
		RegistrationNumber:     in.RegistrationNumber,
		Country:                in.Country,
		RegistrationExpiryDate: in.RegistrationExpiryDate,
		RegistrationStatus:     in.RegistrationStatus,
		Ingredients:            in.Ingredients,
		Indications:            in.Indications,
		Warnings:               in.Warnings,
		Contraindications:      in.Contraindications,
	})
	if err != nil {
		writeErr(w, err)
		return
	}
	created, err := h.Service.CreateMedicine(r.Context(), userID, id, p)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusCreated, created)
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
	if err := h.Service.DeleteMedicine(r.Context(), userID, id, version); err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, map[string]bool{"ok": true})
}
