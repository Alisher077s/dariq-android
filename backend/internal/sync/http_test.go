package sync

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
	"github.com/Alisher077s/dariq-android/backend/internal/metrics"
)

type stubStore struct {
	consent     ConsentState
	consentErr  error
	applyFn     func(context.Context, string, []Operation) ([]OperationResult, error)
	changesResp ChangesResponse
	changesErr  error
}

func (s *stubStore) GetConsent(context.Context, string) (ConsentState, error) {
	return s.consent, s.consentErr
}
func (s *stubStore) SetConsent(_ context.Context, _ string, u ConsentUpdate) (ConsentState, error) {
	s.consent.Enabled = u.Enabled
	s.consent.ConsentVersion++
	return s.consent, nil
}
func (s *stubStore) DeleteCloudData(context.Context, string) error { return nil }
func (s *stubStore) ApplyBatch(ctx context.Context, userID string, ops []Operation) ([]OperationResult, error) {
	if s.applyFn != nil {
		return s.applyFn(ctx, userID, ops)
	}
	return nil, nil
}
func (s *stubStore) ListChanges(context.Context, string, string, int) (ChangesResponse, error) {
	return s.changesResp, s.changesErr
}

func TestSyncHandlerValidationAndErrors(t *testing.T) {
	m := &metrics.Counters{}
	st := &stubStore{
		applyFn: func(_ context.Context, _ string, ops []Operation) ([]OperationResult, error) {
			return []OperationResult{{OperationID: ops[0].OperationID, Status: StatusApplied}}, nil
		},
	}
	h := &Handler{Store: st, Limiter: httputil.NewLimiter(0, 0), Metrics: m}

	// Empty batch rejected.
	w := httptest.NewRecorder()
	h.PostSync(w, httptest.NewRequest("POST", "/api/v1/sync", bytes.NewBufferString(`{"operations":[]}`)), "u1")
	if w.Code != http.StatusBadRequest {
		t.Fatalf("empty batch status=%d", w.Code)
	}

	// Unknown JSON field rejected.
	w = httptest.NewRecorder()
	h.PostSync(w, httptest.NewRequest("POST", "/api/v1/sync", bytes.NewBufferString(`{"userId":"evil","operations":[]}`)), "u1")
	if w.Code != http.StatusBadRequest {
		t.Fatalf("owner injection field must be rejected, got %d", w.Code)
	}

	// Oversized batch (>50 ops) rejected.
	ops := make([]Operation, MaxBatchOperations+1)
	body, _ := json.Marshal(Request{Operations: ops})
	w = httptest.NewRecorder()
	h.PostSync(w, httptest.NewRequest("POST", "/api/v1/sync", bytes.NewReader(body)), "u1")
	if w.Code != http.StatusBadRequest {
		t.Fatalf("oversized batch status=%d", w.Code)
	}

	// Valid limit boundary on GET /changes.
	for _, q := range []string{"?limit=0", "?limit=201", "?limit=abc"} {
		w = httptest.NewRecorder()
		h.GetChanges(w, httptest.NewRequest("GET", "/api/v1/sync/changes"+q, nil), "u1")
		if w.Code != http.StatusBadRequest {
			t.Fatalf("limit %s status=%d", q, w.Code)
		}
	}

	// Expired cursor returns 410 with resetRequired=true.
	st.changesErr = ErrCursorExpired
	w = httptest.NewRecorder()
	h.GetChanges(w, httptest.NewRequest("GET", "/api/v1/sync/changes?cursor=old", nil), "u1")
	if w.Code != http.StatusGone {
		t.Fatalf("expired cursor status=%d body=%s", w.Code, w.Body.String())
	}
	var expired map[string]any
	_ = json.Unmarshal(w.Body.Bytes(), &expired)
	if expired["resetRequired"] != true || expired["code"] != "CURSOR_EXPIRED" {
		t.Fatalf("unexpected expired body: %+v", expired)
	}

	// Metrics counted on valid apply.
	w = httptest.NewRecorder()
	valid := `{"operations":[{"operationId":"7dd20927-1f69-4bf6-bca8-3bcd46eaf334","entityType":"schedule","entityId":"a11ca360-a6e8-43ea-919c-72ecb77d8e1b","baseVersion":0,"deleted":false,"payload":{"medicineId":"93f37a2a-62f8-47c1-8933-e2cc986174aa","dosageText":"Synthetic","hour":9,"minute":0,"weekdays":[1],"startDate":"2026-12-21","endDate":null,"enabled":true,"zoneId":"Asia/Almaty"}}]}`
	h.PostSync(w, httptest.NewRequest("POST", "/api/v1/sync", bytes.NewBufferString(valid)), "u1")
	if w.Code != http.StatusOK || m.SyncApplied.Load() != 1 {
		t.Fatalf("valid sync failed: code=%d applied=%d body=%s", w.Code, m.SyncApplied.Load(), w.Body.String())
	}
}
