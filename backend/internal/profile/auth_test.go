package profile

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"
)

func TestAuthExpirationWrongPasswordAndRateLimit(t *testing.T) {
	vault, err := NewVault(bytes.Repeat([]byte{9}, 32))
	if err != nil {
		t.Fatal(err)
	}
	store := newMemory()
	srv, err := NewServer(store, vault)
	if err != nil {
		t.Fatal(err)
	}
	h := srv.Handler()

	send := func(method, path, token, ip string, body any) int {
		var data []byte
		if body != nil {
			data, _ = json.Marshal(body)
		}
		req := httptest.NewRequest(method, path, bytes.NewReader(data))
		req.RemoteAddr = ip
		if token != "" {
			req.Header.Set("Authorization", "Bearer "+token)
		}
		rec := httptest.NewRecorder()
		h.ServeHTTP(rec, req)
		return rec.Code
	}

	p := Profile{FirstName: "Auth", LastName: "Tester", ShareHealth: false}
	if code := send("POST", "/api/v1/auth/register", "", "10.0.0.1:1000", map[string]any{
		"email": "auth@example.test", "password": "synthetic-strong-password", "profile": p,
	}); code != http.StatusOK {
		t.Fatalf("register: %d", code)
	}

	// Duplicate email returns 409.
	if code := send("POST", "/api/v1/auth/register", "", "10.0.0.2:1000", map[string]any{
		"email": "AUTH@example.test", "password": "synthetic-strong-password", "profile": p,
	}); code != http.StatusConflict {
		t.Fatalf("duplicate email: %d", code)
	}

	// Wrong password returns 401.
	if code := send("POST", "/api/v1/auth/login", "", "10.0.0.3:1000", map[string]string{
		"email": "auth@example.test", "password": "wrong-synthetic-password",
	}); code != http.StatusUnauthorized {
		t.Fatalf("wrong password: %d", code)
	}

	// Expired session token returns 401.
	rec, err := store.ByEmail(context.Background(), "auth@example.test")
	if err != nil {
		t.Fatal(err)
	}
	expiredTok := "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" // 43 chars
	if err := store.Session(context.Background(), TokenHash(expiredTok), rec.ID, time.Now().Add(-time.Minute)); err != nil {
		t.Fatal(err)
	}
	if code := send("GET", "/api/v1/users/me", expiredTok, "10.0.0.4:1000", nil); code != http.StatusUnauthorized {
		t.Fatalf("expired token must return 401, got %d", code)
	}

	// Rate limit triggers 429 on repeated login attempts from same IP.
	limited := false
	for i := 0; i < 25; i++ {
		if send("POST", "/api/v1/auth/login", "", "10.0.0.9:5555", map[string]string{
			"email": "missing@example.test", "password": "bad-password-value",
		}) == http.StatusTooManyRequests {
			limited = true
			break
		}
	}
	if !limited {
		t.Fatal("expected login rate limiter to return 429")
	}
}
