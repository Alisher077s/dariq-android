package httputil

import (
	"encoding/json"
	"errors"
	"io"
	"net"
	"net/http"
	"sync"
	"time"
)

// Reply writes a JSON response with explicit content type and status code.
func Reply(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}

// Fail writes a standardized safe error payload without leaking internals.
func Fail(w http.ResponseWriter, status int, message string, code string) {
	body := map[string]string{"error": message}
	if code != "" {
		body["code"] = code
	}
	Reply(w, status, body)
}

// DecodeStrict parses a single JSON object with size limit and rejects unknown fields
// as well as trailing non-whitespace tokens.
func DecodeStrict(w http.ResponseWriter, r *http.Request, maxBytes int64, dst any) bool {
	if maxBytes <= 0 {
		maxBytes = 32 << 10
	}
	r.Body = http.MaxBytesReader(w, r.Body, maxBytes)
	dec := json.NewDecoder(r.Body)
	dec.DisallowUnknownFields()
	if err := dec.Decode(dst); err != nil {
		var maxErr *http.MaxBytesError
		if errors.As(err, &maxErr) {
			Fail(w, http.StatusRequestEntityTooLarge, "request body too large", "PAYLOAD_TOO_LARGE")
			return false
		}
		Fail(w, http.StatusBadRequest, "invalid input", "INVALID_INPUT")
		return false
	}
	if err := dec.Decode(&struct{}{}); err != io.EOF {
		Fail(w, http.StatusBadRequest, "invalid input", "INVALID_INPUT")
		return false
	}
	return true
}

// Limiter is a bounded process-local fixed-window rate limiter keyed by category and remote host.
type Limiter struct {
	mu       sync.Mutex
	attempts map[string]attempt
	window   time.Duration
	maxKeys  int
	now      func() time.Time
}

type attempt struct {
	count int
	until time.Time
}

// NewLimiter constructs a bounded limiter. Default window is 5 minutes and maxKeys is 4096.
func NewLimiter(window time.Duration, maxKeys int) *Limiter {
	if window <= 0 {
		window = 5 * time.Minute
	}
	if maxKeys <= 0 {
		maxKeys = 4096
	}
	return &Limiter{
		attempts: make(map[string]attempt),
		window:   window,
		maxKeys:  maxKeys,
		now:      time.Now,
	}
}

// Allow increments and checks the counter for (kind, clientKey). Returns false when rate-limited.
func (l *Limiter) Allow(kind, clientKey string, max int) bool {
	key := kind + ":" + clientKey
	now := l.now()
	l.mu.Lock()
	defer l.mu.Unlock()
	for k, v := range l.attempts {
		if now.After(v.until) {
			delete(l.attempts, k)
		}
	}
	a, ok := l.attempts[key]
	if !ok {
		if len(l.attempts) >= l.maxKeys {
			return false
		}
		a = attempt{until: now.Add(l.window)}
	}
	if a.count >= max {
		return false
	}
	a.count++
	l.attempts[key] = a
	return true
}

// ClientIP extracts the remote host without port from an HTTP request.
func ClientIP(r *http.Request) string {
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		return r.RemoteAddr
	}
	return host
}

// RequireRateLimit checks the limiter and writes a 429 response with Retry-After on denial.
func (l *Limiter) RequireRateLimit(w http.ResponseWriter, r *http.Request, kind string, max int) bool {
	if l == nil {
		return true
	}
	if !l.Allow(kind, ClientIP(r), max) {
		w.Header().Set("Retry-After", "60")
		Fail(w, http.StatusTooManyRequests, "try later", "RATE_LIMITED")
		return false
	}
	return true
}
