package metrics

import (
	"net/http"
	"sync/atomic"
)

// Counters records aggregate operational counts without storing any PII,
// tokens, emails, IINs, medicine names, or request payloads.
type Counters struct {
	Requests2xx atomic.Uint64
	Requests4xx atomic.Uint64
	Requests5xx atomic.Uint64
	RateLimited atomic.Uint64

	SyncApplied  atomic.Uint64
	SyncConflict atomic.Uint64
	SyncRejected atomic.Uint64

	AuthRegister atomic.Uint64
	AuthLoginOK  atomic.Uint64
	AuthLoginErr atomic.Uint64
	AuthLogout   atomic.Uint64
}

// Snapshot is a JSON-safe immutable view of Counters.
type Snapshot struct {
	Requests2xx  uint64 `json:"requests2xx"`
	Requests4xx  uint64 `json:"requests4xx"`
	Requests5xx  uint64 `json:"requests5xx"`
	RateLimited  uint64 `json:"rateLimited"`
	SyncApplied  uint64 `json:"syncApplied"`
	SyncConflict uint64 `json:"syncConflict"`
	SyncRejected uint64 `json:"syncRejected"`
	AuthRegister uint64 `json:"authRegister"`
	AuthLoginOK  uint64 `json:"authLoginOk"`
	AuthLoginErr uint64 `json:"authLoginErr"`
	AuthLogout   uint64 `json:"authLogout"`
}

func (c *Counters) Snapshot() Snapshot {
	if c == nil {
		return Snapshot{}
	}
	return Snapshot{
		Requests2xx:  c.Requests2xx.Load(),
		Requests4xx:  c.Requests4xx.Load(),
		Requests5xx:  c.Requests5xx.Load(),
		RateLimited:  c.RateLimited.Load(),
		SyncApplied:  c.SyncApplied.Load(),
		SyncConflict: c.SyncConflict.Load(),
		SyncRejected: c.SyncRejected.Load(),
		AuthRegister: c.AuthRegister.Load(),
		AuthLoginOK:  c.AuthLoginOK.Load(),
		AuthLoginErr: c.AuthLoginErr.Load(),
		AuthLogout:   c.AuthLogout.Load(),
	}
}

type statusRecorder struct {
	http.ResponseWriter
	status int
}

func (r *statusRecorder) WriteHeader(code int) {
	r.status = code
	r.ResponseWriter.WriteHeader(code)
}

// Wrap records HTTP status class counts without touching bodies, headers, or paths with IDs.
func (c *Counters) Wrap(next http.Handler) http.Handler {
	if c == nil {
		return next
	}
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		rec := &statusRecorder{ResponseWriter: w, status: http.StatusOK}
		next.ServeHTTP(rec, r)
		switch {
		case rec.status == http.StatusTooManyRequests:
			c.RateLimited.Add(1)
			c.Requests4xx.Add(1)
		case rec.status >= 500:
			c.Requests5xx.Add(1)
		case rec.status >= 400:
			c.Requests4xx.Add(1)
		case rec.status >= 200:
			c.Requests2xx.Add(1)
		}
	})
}
