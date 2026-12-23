package sync

import (
	"context"
	"errors"
	"net/http"
	"strconv"

	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
	"github.com/Alisher077s/dariq-android/backend/internal/metrics"
)

// Store defines the persistence contract used by sync.Handler.
type Store interface {
	GetConsent(ctx context.Context, userID string) (ConsentState, error)
	SetConsent(ctx context.Context, userID string, upd ConsentUpdate) (ConsentState, error)
	DeleteCloudData(ctx context.Context, userID string) error
	ApplyBatch(ctx context.Context, userID string, ops []Operation) ([]OperationResult, error)
	ListChanges(ctx context.Context, userID, cursor string, limit int) (ChangesResponse, error)
}

// Handler serves /api/v1/sync/* HTTP endpoints.
type Handler struct {
	Store   Store
	Limiter *httputil.Limiter
	Metrics *metrics.Counters
}

func (h *Handler) GetConsent(w http.ResponseWriter, r *http.Request, userID string) {
	state, err := h.Store.GetConsent(r.Context(), userID)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, state)
}

func (h *Handler) PutConsent(w http.ResponseWriter, r *http.Request, userID string) {
	var in ConsentUpdate
	if !httputil.DecodeStrict(w, r, 4<<10, &in) {
		return
	}
	state, err := h.Store.SetConsent(r.Context(), userID, in)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, state)
}

func (h *Handler) DeleteData(w http.ResponseWriter, r *http.Request, userID string) {
	if err := h.Store.DeleteCloudData(r.Context(), userID); err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, map[string]bool{"ok": true})
}

func (h *Handler) PostSync(w http.ResponseWriter, r *http.Request, userID string) {
	if !h.Limiter.RequireRateLimit(w, r, "sync-push", 60) {
		return
	}
	var in Request
	if !httputil.DecodeStrict(w, r, MaxBatchBytes, &in) {
		return
	}
	if len(in.Operations) == 0 || len(in.Operations) > MaxBatchOperations {
		httputil.Fail(w, http.StatusBadRequest, "operations count must be between 1 and 50", "INVALID_BATCH_SIZE")
		return
	}
	results, err := h.Store.ApplyBatch(r.Context(), userID, in.Operations)
	if err != nil {
		writeErr(w, err)
		return
	}
	if h.Metrics != nil {
		for _, res := range results {
			switch res.Status {
			case StatusApplied:
				h.Metrics.SyncApplied.Add(1)
			case StatusConflict:
				h.Metrics.SyncConflict.Add(1)
			case StatusRejected:
				h.Metrics.SyncRejected.Add(1)
			}
		}
	}
	httputil.Reply(w, http.StatusOK, Response{Results: results})
}

func (h *Handler) GetChanges(w http.ResponseWriter, r *http.Request, userID string) {
	if !h.Limiter.RequireRateLimit(w, r, "sync-pull", 120) {
		return
	}
	limit := DefaultChangesLimit
	if raw := r.URL.Query().Get("limit"); raw != "" {
		n, err := strconv.Atoi(raw)
		if err != nil || n < 1 || n > MaxChangesLimit {
			httputil.Fail(w, http.StatusBadRequest, "limit must be between 1 and 200", "INVALID_LIMIT")
			return
		}
		limit = n
	}
	cursor := r.URL.Query().Get("cursor")
	resp, err := h.Store.ListChanges(r.Context(), userID, cursor, limit)
	if err != nil {
		writeErr(w, err)
		return
	}
	httputil.Reply(w, http.StatusOK, resp)
}

func writeErr(w http.ResponseWriter, err error) {
	switch {
	case errors.Is(err, ErrConsentRequired):
		httputil.Fail(w, http.StatusForbidden, "cloud sync consent required", "CONSENT_REQUIRED")
	case errors.Is(err, ErrCursorInvalid):
		httputil.Fail(w, http.StatusBadRequest, "invalid cursor", "CURSOR_INVALID")
	case errors.Is(err, ErrCursorExpired):
		httputil.Reply(w, http.StatusGone, map[string]any{
			"error":         "cursor expired",
			"code":          "CURSOR_EXPIRED",
			"resetRequired": true,
		})
	case errors.Is(err, ErrInvalid):
		httputil.Fail(w, http.StatusBadRequest, "invalid input", "INVALID_INPUT")
	case errors.Is(err, ErrNotFound):
		httputil.Fail(w, http.StatusNotFound, "not found", "NOT_FOUND")
	case errors.Is(err, ErrConflict):
		httputil.Fail(w, http.StatusConflict, "conflict", "CONFLICT")
	default:
		httputil.Fail(w, http.StatusInternalServerError, "internal error", "INTERNAL_ERROR")
	}
}
