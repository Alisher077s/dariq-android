package profile

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"errors"
	"github.com/Alisher077s/dariq-android/backend/internal/metrics"
	"io"
	"net"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"
	"unicode/utf8"
)

type Server struct {
	store    Store
	vault    *Vault
	dummy    []byte
	slots    chan struct{}
	mu       sync.Mutex
	attempts map[string]attempt
	metrics  *metrics.Counters
}

// SetMetrics attaches non-PII operational counters to auth outcomes.
func (s *Server) SetMetrics(c *metrics.Counters) { s.metrics = c }

type attempt struct {
	count int
	until time.Time
}
type identityKey struct{}

func NewServer(store Store, vault *Vault) (*Server, error) {
	dummy, err := HashPassword("unusable-dummy-password")
	if err != nil {
		return nil, err
	}
	return &Server{store: store, vault: vault, dummy: dummy, slots: make(chan struct{}, 4), attempts: map[string]attempt{}}, nil
}
func (s *Server) Handler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /healthz", func(w http.ResponseWriter, r *http.Request) { reply(w, 200, map[string]string{"status": "ok"}) })
	mux.HandleFunc("POST /api/v1/auth/register", s.register)
	mux.HandleFunc("POST /api/v1/auth/login", s.login)
	mux.HandleFunc("POST /api/v1/auth/logout", s.auth(s.logout, false))
	mux.HandleFunc("GET /api/v1/users/me", s.auth(s.me, false))
	mux.HandleFunc("PUT /api/v1/users/me", s.auth(s.updateMe, false))
	mux.HandleFunc("GET /api/v1/admin/users", s.auth(s.list, true))
	mux.HandleFunc("GET /api/v1/admin/users/{id}", s.auth(s.getUser, true))
	mux.HandleFunc("PUT /api/v1/admin/users/{id}", s.auth(s.updateUser, true))
	mux.HandleFunc("POST /api/v1/admin/users/{id}/block", s.auth(s.block(true), true))
	mux.HandleFunc("POST /api/v1/admin/users/{id}/unblock", s.auth(s.block(false), true))
	mux.HandleFunc("GET /api/v1/admin/audit", s.auth(s.auditLog, true))
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		mux.ServeHTTP(w, r)
	})
}
func reply(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}
func fail(w http.ResponseWriter, err error) {
	status, message := 500, "internal error"
	switch {
	case errors.Is(err, ErrInvalid):
		status, message = 400, "invalid input"
	case errors.Is(err, ErrUnauthorized):
		status, message = 401, "authentication required"
	case errors.Is(err, ErrForbidden):
		status, message = 403, "access denied"
	case errors.Is(err, ErrBlocked):
		status, message = 403, "account blocked"
	case errors.Is(err, ErrNotFound):
		status, message = 404, "not found"
	case errors.Is(err, ErrConflict):
		status, message = 409, "conflict"
	}
	reply(w, status, map[string]string{"error": message})
}
func decode(w http.ResponseWriter, r *http.Request, v any) bool {
	r.Body = http.MaxBytesReader(w, r.Body, 32<<10)
	d := json.NewDecoder(r.Body)
	d.DisallowUnknownFields()
	if d.Decode(v) != nil || d.Decode(&struct{}{}) != io.EOF {
		fail(w, ErrInvalid)
		return false
	}
	return true
}
func (s *Server) allowed(w http.ResponseWriter, r *http.Request, kind string, max int) bool {
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		host = r.RemoteAddr
	}
	key := kind + ":" + host
	now := time.Now()
	s.mu.Lock()
	defer s.mu.Unlock()
	for k, v := range s.attempts {
		if now.After(v.until) {
			delete(s.attempts, k)
		}
	}
	a, ok := s.attempts[key]
	if !ok {
		if len(s.attempts) >= 4096 {
			reply(w, 429, map[string]string{"error": "try later"})
			return false
		}
		a = attempt{until: now.Add(5 * time.Minute)}
	}
	if a.count >= max {
		w.Header().Set("Retry-After", "300")
		reply(w, 429, map[string]string{"error": "try later"})
		return false
	}
	a.count++
	s.attempts[key] = a
	return true
}
func (s *Server) passwordWork(w http.ResponseWriter) (func(), bool) {
	select {
	case s.slots <- struct{}{}:
		return func() { <-s.slots }, true
	default:
		reply(w, 503, map[string]string{"error": "try later"})
		return nil, false
	}
}

type credentials struct {
	Email    string `json:"email"`
	Password string `json:"password"`
}
type registration struct {
	Email    string  `json:"email"`
	Password string  `json:"password"`
	Profile  Profile `json:"profile"`
}

func passwordValid(p string) bool { return utf8.RuneCountInString(p) >= 12 && len(p) <= 128 }
func (s *Server) register(w http.ResponseWriter, r *http.Request) {
	if !s.allowed(w, r, "register", 10) {
		return
	}
	var in registration
	if !decode(w, r, &in) {
		return
	}
	email, err := Email(in.Email)
	if err != nil || !passwordValid(in.Password) {
		fail(w, ErrInvalid)
		return
	}
	p, err := Validate(in.Profile)
	if err != nil {
		fail(w, err)
		return
	}
	release, ok := s.passwordWork(w)
	if !ok {
		return
	}
	defer release()
	record, err := s.newRecord(email, in.Password, "user", p)
	if err != nil {
		fail(w, err)
		return
	}
	if err = s.store.Create(r.Context(), record); err != nil {
		fail(w, err)
		return
	}
	if s.metrics != nil {
		s.metrics.AuthRegister.Add(1)
	}
	s.issue(w, r, record)
}
func (s *Server) newRecord(email, password, role string, p Profile) (Record, error) {
	id, err := NewID()
	if err != nil {
		return Record{}, err
	}
	hash, err := HashPassword(password)
	if err != nil {
		return Record{}, err
	}
	data, err := s.vault.Seal(id, p)
	return Record{ID: id, Email: email, Role: role, PasswordHash: hash, Ciphertext: data, Version: 1}, err
}
func (s *Server) login(w http.ResponseWriter, r *http.Request) {
	if !s.allowed(w, r, "login", 20) {
		return
	}
	var in credentials
	if !decode(w, r, &in) {
		return
	}
	email, err := Email(in.Email)
	if err != nil || len(in.Password) > 128 {
		fail(w, ErrUnauthorized)
		return
	}
	record, err := s.store.ByEmail(r.Context(), email)
	if err != nil && !errors.Is(err, ErrNotFound) {
		fail(w, err)
		return
	}
	hash := record.PasswordHash
	if errors.Is(err, ErrNotFound) {
		hash = s.dummy
	}
	release, ok := s.passwordWork(w)
	if !ok {
		return
	}
	defer release()
	valid := CheckPassword(in.Password, hash)
	if !valid || record.ID == "" {
		if s.metrics != nil {
			s.metrics.AuthLoginErr.Add(1)
		}
		fail(w, ErrUnauthorized)
		return
	}
	if record.Blocked {
		fail(w, ErrBlocked)
		return
	}
	if s.metrics != nil {
		s.metrics.AuthLoginOK.Add(1)
	}
	s.issue(w, r, record)
}
func (s *Server) public(record Record) (User, error) {
	p, err := s.vault.Open(record.ID, record.Ciphertext)
	return User{ID: record.ID, Email: record.Email, Role: record.Role, Profile: p, Version: record.Version}, err
}
func (s *Server) issue(w http.ResponseWriter, r *http.Request, record Record) {
	user, err := s.public(record)
	if err != nil {
		fail(w, err)
		return
	}
	random, err := Random(32)
	if err != nil {
		fail(w, err)
		return
	}
	token := base64.RawURLEncoding.EncodeToString(random)
	if err = s.store.Session(r.Context(), TokenHash(token), record.ID, time.Now().Add(12*time.Hour)); err != nil {
		fail(w, err)
		return
	}
	reply(w, 200, map[string]any{"token": token, "user": user})
}

// Authenticate verifies the Bearer opaque session token and returns the owning user record.
func (s *Server) Authenticate(r *http.Request) (Record, error) {
	h := r.Header.Get("Authorization")
	if !strings.HasPrefix(h, "Bearer ") {
		return Record{}, ErrUnauthorized
	}
	token := strings.TrimPrefix(h, "Bearer ")
	if len(token) != 43 {
		return Record{}, ErrUnauthorized
	}
	record, err := s.store.SessionUser(r.Context(), TokenHash(token), time.Now())
	if errors.Is(err, ErrNotFound) {
		return Record{}, ErrUnauthorized
	}
	if err != nil {
		return Record{}, err
	}
	if record.Blocked {
		return Record{}, ErrUnauthorized
	}
	return record, nil
}

// AuthHandler protects an HTTP handler using the existing opaque Bearer session scheme.
func (s *Server) AuthHandler(next func(http.ResponseWriter, *http.Request, Record)) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("X-Content-Type-Options", "nosniff")
		record, err := s.Authenticate(r)
		if err != nil {
			fail(w, err)
			return
		}
		next(w, r, record)
	}
}

func (s *Server) auth(next http.HandlerFunc, admin bool) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		record, err := s.Authenticate(r)
		if err != nil {
			fail(w, err)
			return
		}
		if admin && record.Role != "admin" {
			fail(w, ErrForbidden)
			return
		}
		next(w, r.WithContext(context.WithValue(r.Context(), identityKey{}, record)))
	}
}
func identity(r *http.Request) Record { return r.Context().Value(identityKey{}).(Record) }
func (s *Server) logout(w http.ResponseWriter, r *http.Request) {
	err := s.store.DeleteSession(r.Context(), TokenHash(strings.TrimPrefix(r.Header.Get("Authorization"), "Bearer ")))
	if err != nil {
		fail(w, err)
		return
	}
	if s.metrics != nil {
		s.metrics.AuthLogout.Add(1)
	}
	reply(w, 200, map[string]bool{"ok": true})
}
func (s *Server) me(w http.ResponseWriter, r *http.Request) {
	user, err := s.public(identity(r))
	if err != nil {
		fail(w, err)
		return
	}
	reply(w, 200, user)
}

type update struct {
	Profile Profile `json:"profile"`
	Version int64   `json:"version"`
}

func (s *Server) save(w http.ResponseWriter, r *http.Request, subject Record, admin bool) {
	var in update
	if !decode(w, r, &in) {
		return
	}
	if in.Version < 1 {
		fail(w, ErrInvalid)
		return
	}
	if in.Version != subject.Version {
		fail(w, ErrConflict)
		return
	}
	old, err := s.vault.Open(subject.ID, subject.Ciphertext)
	if err != nil {
		fail(w, err)
		return
	}
	if admin && in.Profile.ShareHealth != old.ShareHealth {
		fail(w, ErrForbidden)
		return
	}
	p, err := Validate(in.Profile)
	if err != nil {
		fail(w, err)
		return
	}
	data, err := s.vault.Seal(subject.ID, p)
	if err != nil {
		fail(w, err)
		return
	}
	action := "profile.update.self"
	if admin {
		action = "profile.update.admin"
	}
	updated, err := s.store.Update(r.Context(), subject.ID, in.Version, data, identity(r).ID, action)
	if err != nil {
		fail(w, err)
		return
	}
	user, err := s.public(updated)
	if err != nil {
		fail(w, err)
		return
	}
	reply(w, 200, user)
}
func (s *Server) updateMe(w http.ResponseWriter, r *http.Request) { s.save(w, r, identity(r), false) }
func (s *Server) updateUser(w http.ResponseWriter, r *http.Request) {
	subject, err := s.store.ByID(r.Context(), r.PathValue("id"))
	if err != nil {
		fail(w, err)
		return
	}
	s.save(w, r, subject, true)
}
func (s *Server) getUser(w http.ResponseWriter, r *http.Request) {
	subject, err := s.store.ByID(r.Context(), r.PathValue("id"))
	if err != nil {
		fail(w, err)
		return
	}
	if err = s.store.Audit(r.Context(), identity(r).ID, subject.ID, "profile.read.admin"); err != nil {
		fail(w, err)
		return
	}
	user, err := s.public(subject)
	if err != nil {
		fail(w, err)
		return
	}
	reply(w, 200, user)
}
func offsetParam(w http.ResponseWriter, r *http.Request) (int, bool) {
	raw := r.URL.Query().Get("offset")
	if raw == "" {
		return 0, true
	}
	n, err := strconv.Atoi(raw)
	if err != nil || n < 0 || n > 1000000 {
		fail(w, ErrInvalid)
		return 0, false
	}
	return n, true
}

// block blocks or unblocks another user's account. Administrator accounts cannot be blocked here,
// so administrators cannot lock themselves or each other out.
func (s *Server) block(blocked bool) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		subject, err := s.store.ByID(r.Context(), r.PathValue("id"))
		if err != nil {
			fail(w, err)
			return
		}
		if subject.Role == "admin" {
			fail(w, ErrForbidden)
			return
		}
		updated, err := s.store.SetBlocked(r.Context(), subject.ID, blocked, identity(r).ID)
		if err != nil {
			fail(w, err)
			return
		}
		reply(w, 200, map[string]any{"id": updated.ID, "blocked": updated.Blocked})
	}
}

func (s *Server) auditLog(w http.ResponseWriter, r *http.Request) {
	offset, ok := offsetParam(w, r)
	if !ok {
		return
	}
	entries, err := s.store.AuditLog(r.Context(), 50, offset)
	if err != nil {
		fail(w, err)
		return
	}
	reply(w, 200, map[string]any{"entries": entries, "nextOffset": offset + len(entries), "hasMore": len(entries) == 50})
}

func (s *Server) list(w http.ResponseWriter, r *http.Request) {
	offset, ok := offsetParam(w, r)
	if !ok {
		return
	}
	records, err := s.store.List(r.Context(), 50, offset)
	if err != nil {
		fail(w, err)
		return
	}
	if err = s.store.Audit(r.Context(), identity(r).ID, identity(r).ID, "users.list.admin"); err != nil {
		fail(w, err)
		return
	}
	type summary struct {
		ID        string `json:"id"`
		Email     string `json:"email"`
		FirstName string `json:"firstName"`
		LastName  string `json:"lastName"`
		Role      string `json:"role"`
		Blocked   bool   `json:"blocked"`
	}
	result := make([]summary, 0, len(records))
	for _, record := range records {
		p, err := s.vault.Open(record.ID, record.Ciphertext)
		if err != nil {
			fail(w, err)
			return
		}
		result = append(result, summary{record.ID, record.Email, p.FirstName, p.LastName, record.Role, record.Blocked})
	}
	reply(w, 200, map[string]any{"users": result, "nextOffset": offset + len(result), "hasMore": len(result) == 50})
}
