package favorite

import (
	"context"
	"errors"
	"net/http"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
)

var (
	ErrInvalid         = errors.New("invalid favorite")
	ErrNotFound        = errors.New("favorite not found")
	ErrConflict        = errors.New("favorite conflict")
	ErrConsentRequired = errors.New("sync consent required")
)

// Payload holds the sync payload for a favorite record.
type Payload struct {
	MedicineID string `json:"medicineId"`
}

// Favorite represents a saved personal medicine belonging to a user.
type Favorite struct {
	ID         string    `json:"id"`
	MedicineID string    `json:"medicineId"`
	Version    int64     `json:"version"`
	UpdatedAt  time.Time `json:"updatedAt"`
}

// Validate normalizes and verifies a favorite payload.
func Validate(p Payload) (Payload, error) {
	id, err := httputil.ValidateUUID(p.MedicineID)
	if err != nil {
		return p, ErrInvalid
	}
	p.MedicineID = id
	return p, nil
}

// Service abstracts persistence for favorite endpoints.
type Service interface {
	ListFavorites(ctx context.Context, userID string) ([]Favorite, error)
	AddFavorite(ctx context.Context, userID, id, medicineID string) (Favorite, error)
	DeleteFavorite(ctx context.Context, userID, id string) error
}

type createRequest struct {
	ID         string `json:"id,omitempty"`
	MedicineID string `json:"medicineId"`
}

// Handler serves REST routes for user favorites.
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
	items, err := h.Service.ListFavorites(r.Context(), userID)
	if err != nil {
		writeErr(w, err)
		return
	}
	if items == nil {
		items = []Favorite{}
	}
	httputil.Reply(w, http.StatusOK, map[string]any{"favorites": items})
}

func (h *Handler) Create(w http.ResponseWriter, r *http.Request, userID string) {
	var in createRequest
	if !httputil.DecodeStrict(w, r, 4<<10, &in) {
		return
	}
	medID, err := httputil.ValidateUUID(in.MedicineID)
	if err != nil {
		writeErr(w, err)
		return
	}
	id := in.ID
	if id == "" {
		id, err = httputil.NewUUID()
	} else {
		id, err = httputil.ValidateUUID(id)
	}
	if err != nil {
		writeErr(w, err)
		return
	}
	item, err := h.Service.AddFavorite(r.Context(), userID, id, medID)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusCreated, item)
}

func (h *Handler) Delete(w http.ResponseWriter, r *http.Request, userID string) {
	id, err := httputil.ValidateUUID(r.PathValue("id"))
	if err != nil {
		writeErr(w, err)
		return
	}
	if err := h.Service.DeleteFavorite(r.Context(), userID, id); err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, map[string]bool{"ok": true})
}
