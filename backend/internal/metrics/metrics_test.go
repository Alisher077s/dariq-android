package metrics

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestCountersNoPIIAndStatusClasses(t *testing.T) {
	c := &Counters{}
	h := c.Wrap(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/ok":
			w.WriteHeader(http.StatusOK)
		case "/bad":
			w.WriteHeader(http.StatusBadRequest)
		case "/limit":
			w.WriteHeader(http.StatusTooManyRequests)
		case "/err":
			w.WriteHeader(http.StatusInternalServerError)
		}
	}))
	for _, p := range []string{"/ok", "/ok", "/bad", "/limit", "/err"} {
		h.ServeHTTP(httptest.NewRecorder(), httptest.NewRequest("GET", p, nil))
	}
	c.SyncApplied.Add(3)
	snap := c.Snapshot()
	if snap.Requests2xx != 2 || snap.Requests4xx != 2 || snap.RateLimited != 1 || snap.Requests5xx != 1 || snap.SyncApplied != 3 {
		t.Fatalf("unexpected snapshot: %+v", snap)
	}
	raw, err := json.Marshal(snap)
	if err != nil {
		t.Fatal(err)
	}
	s := string(raw)
	for _, forbidden := range []string{"email", "token", "iin", "dosage", "medicine", "password", "payload"} {
		if strings.Contains(strings.ToLower(s), forbidden) {
			t.Fatalf("metrics snapshot must not expose %q: %s", forbidden, s)
		}
	}
}
