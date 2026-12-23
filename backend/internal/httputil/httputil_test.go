package httputil

import (
	"bytes"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestDecodeStrict(t *testing.T) {
	type payload struct {
		Name string `json:"name"`
	}
	cases := []struct {
		name       string
		body       string
		maxBytes   int64
		wantOK     bool
		wantStatus int
	}{
		{"valid", `{"name":"ok"}`, 1024, true, 200},
		{"unknown field", `{"name":"ok","extra":1}`, 1024, false, http.StatusBadRequest},
		{"trailing garbage", `{"name":"ok"} {}`, 1024, false, http.StatusBadRequest},
		{"invalid json", `{"name":`, 1024, false, http.StatusBadRequest},
		{"too large", `{"name":"` + strings.Repeat("a", 200) + `"}`, 64, false, http.StatusRequestEntityTooLarge},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			w := httptest.NewRecorder()
			r := httptest.NewRequest("POST", "/", bytes.NewBufferString(tc.body))
			var dst payload
			ok := DecodeStrict(w, r, tc.maxBytes, &dst)
			if ok != tc.wantOK {
				t.Fatalf("ok=%v want=%v code=%d body=%s", ok, tc.wantOK, w.Code, w.Body.String())
			}
			if !tc.wantOK && w.Code != tc.wantStatus {
				t.Fatalf("status=%d want=%d", w.Code, tc.wantStatus)
			}
		})
	}
}

func TestLimiterWindowAndCapacity(t *testing.T) {
	l := NewLimiter(time.Minute, 2)
	now := time.Unix(1000, 0)
	l.now = func() time.Time { return now }

	if !l.Allow("sync", "ip1", 2) || !l.Allow("sync", "ip1", 2) {
		t.Fatal("first two requests must pass")
	}
	if l.Allow("sync", "ip1", 2) {
		t.Fatal("third request must be denied")
	}
	if !l.Allow("sync", "ip2", 1) {
		t.Fatal("different client must pass within capacity")
	}
	if l.Allow("sync", "ip3", 1) {
		t.Fatal("capacity cap must deny new client key")
	}

	now = now.Add(2 * time.Minute)
	if !l.Allow("sync", "ip1", 2) {
		t.Fatal("expired entries must clear and allow new requests")
	}
}
