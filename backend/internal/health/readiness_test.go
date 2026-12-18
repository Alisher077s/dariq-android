package health

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestReady(t *testing.T) {
	for _, tc := range []struct {
		err    error
		status int
	}{
		{nil, http.StatusOK}, {errors.New("private database details"), http.StatusServiceUnavailable},
	} {
		w := httptest.NewRecorder()
		Ready(func(ctx context.Context) error {
			if _, ok := ctx.Deadline(); !ok {
				t.Error("missing timeout")
			}
			return tc.err
		})(w, httptest.NewRequest("GET", "/readyz", nil))
		if w.Code != tc.status || strings.Contains(w.Body.String(), "private") {
			t.Fatalf("response: %d %s", w.Code, w.Body.String())
		}
	}
}
