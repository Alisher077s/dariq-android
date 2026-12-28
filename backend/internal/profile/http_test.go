package profile

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http/httptest"
	"sync"
	"testing"
	"time"
)

type memoryStore struct {
	mu       sync.Mutex
	users    map[string]Record
	sessions map[string]struct {
		id     string
		expiry time.Time
	}
	audits []string
}

func newMemory() *memoryStore {
	return &memoryStore{users: map[string]Record{}, sessions: map[string]struct {
		id     string
		expiry time.Time
	}{}}
}
func (m *memoryStore) Create(_ context.Context, r Record) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	for _, u := range m.users {
		if u.Email == r.Email {
			return ErrConflict
		}
	}
	r.Version = 1
	m.users[r.ID] = r
	return nil
}
func (m *memoryStore) ByEmail(_ context.Context, email string) (Record, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	for _, u := range m.users {
		if u.Email == email {
			return u, nil
		}
	}
	return Record{}, ErrNotFound
}
func (m *memoryStore) ByID(_ context.Context, id string) (Record, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	u, ok := m.users[id]
	if !ok {
		return Record{}, ErrNotFound
	}
	return u, nil
}
func (m *memoryStore) Session(_ context.Context, h []byte, id string, expiry time.Time) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.sessions[string(h)] = struct {
		id     string
		expiry time.Time
	}{id, expiry}
	return nil
}
func (m *memoryStore) SessionUser(_ context.Context, h []byte, now time.Time) (Record, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	s, ok := m.sessions[string(h)]
	if !ok || !s.expiry.After(now) {
		return Record{}, ErrNotFound
	}
	u, ok := m.users[s.id]
	if !ok {
		return Record{}, ErrNotFound
	}
	return u, nil
}
func (m *memoryStore) DeleteSession(_ context.Context, h []byte) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	delete(m.sessions, string(h))
	return nil
}
func (m *memoryStore) List(_ context.Context, limit, offset int) ([]Record, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	out := []Record{}
	for _, u := range m.users {
		out = append(out, u)
	}
	if offset >= len(out) {
		return []Record{}, nil
	}
	out = out[offset:]
	if len(out) > limit {
		out = out[:limit]
	}
	return out, nil
}
func (m *memoryStore) Update(_ context.Context, id string, version int64, cipher []byte, actor, action string) (Record, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	u, ok := m.users[id]
	if !ok || u.Version != version {
		return Record{}, ErrConflict
	}
	u.Ciphertext = cipher
	u.Version++
	m.users[id] = u
	m.audits = append(m.audits, action)
	return u, nil
}
func (m *memoryStore) Audit(_ context.Context, actor, subject, action string) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.audits = append(m.audits, action)
	return nil
}
func TestProfileAPI(t *testing.T) {
	vault, err := NewVault(bytes.Repeat([]byte{7}, 32))
	if err != nil {
		t.Fatal(err)
	}
	store := newMemory()
	srv, err := NewServer(store, vault)
	if err != nil {
		t.Fatal(err)
	}
	handler := srv.Handler()
	call := func(method, path, token string, body any) (int, map[string]any) {
		t.Helper()
		var data []byte
		if body != nil {
			data, err = json.Marshal(body)
			if err != nil {
				t.Fatal(err)
			}
		}
		req := httptest.NewRequest(method, path, bytes.NewReader(data))
		if token != "" {
			req.Header.Set("Authorization", "Bearer "+token)
		}
		rec := httptest.NewRecorder()
		handler.ServeHTTP(rec, req)
		result := map[string]any{}
		_ = json.Unmarshal(rec.Body.Bytes(), &result)
		return rec.Code, result
	}
	p := Profile{FirstName: "Test", LastName: "User", ShareHealth: true, IIN: "000000000000", Conditions: []string{"Example"}}
	status, data := call("POST", "/api/v1/auth/register", "", map[string]any{"email": "user@example.test", "password": "long-test-password", "profile": p})
	if status != 200 {
		t.Fatalf("register: %d", status)
	}
	token := data["token"].(string)
	user := data["user"].(map[string]any)
	id := user["id"].(string)
	if status, _ = call("GET", "/api/v1/admin/users", token, nil); status != 403 {
		t.Fatalf("user admin access: %d", status)
	}
	if status, _ = call("GET", "/api/v1/users/me", "", nil); status != 401 {
		t.Fatalf("anonymous: %d", status)
	}
	if status, _ = call("PUT", "/api/v1/users/me", token, map[string]any{"profile": p, "version": 1}); status != 200 {
		t.Fatalf("update: %d", status)
	}
	if status, _ = call("PUT", "/api/v1/users/me", token, map[string]any{"profile": p, "version": 1}); status != 409 {
		t.Fatalf("stale update: %d", status)
	}
	admin, err := srv.newRecord("admin@example.test", "long-admin-password", "admin", Profile{FirstName: "Test", LastName: "Admin"})
	if err != nil {
		t.Fatal(err)
	}
	if err = store.Create(context.Background(), admin); err != nil {
		t.Fatal(err)
	}
	status, data = call("POST", "/api/v1/auth/login", "", map[string]string{"email": "admin@example.test", "password": "long-admin-password"})
	if status != 200 {
		t.Fatalf("admin login: %d", status)
	}
	adminToken := data["token"].(string)
	if status, _ = call("GET", "/api/v1/admin/users/"+id, adminToken, nil); status != 200 {
		t.Fatalf("admin read: %d", status)
	}
	p.ShareHealth = false
	p.IIN = ""
	p.Conditions = nil
	if status, _ = call("PUT", "/api/v1/admin/users/"+id, adminToken, map[string]any{"profile": p, "version": 2}); status != 403 {
		t.Fatalf("admin changed consent: %d", status)
	}
	if status, _ = call("POST", "/api/v1/auth/logout", token, nil); status != 200 {
		t.Fatalf("logout: %d", status)
	}
	if status, _ = call("GET", "/api/v1/users/me", token, nil); status != 401 {
		t.Fatalf("revoked token: %d", status)
	}
}
func TestVaultAndValidation(t *testing.T) {
	v, err := NewVault(bytes.Repeat([]byte{1}, 32))
	if err != nil {
		t.Fatal(err)
	}
	p := Profile{FirstName: "Test", LastName: "User", ShareHealth: true, IIN: "000000000000"}
	sealed, err := v.Seal("one", p)
	if err != nil {
		t.Fatal(err)
	}
	if _, err = v.Open("two", sealed); err == nil {
		t.Fatal("ciphertext must be bound to user")
	}
	sealed[len(sealed)-1] ^= 1
	if _, err = v.Open("one", sealed); err == nil {
		t.Fatal("tampering accepted")
	}
	p.ShareHealth = false
	if _, err = Validate(p); err == nil {
		t.Fatal("sensitive fields without consent accepted")
	}
}

func (m *memoryStore) SetBlocked(_ context.Context, id string, blocked bool, actor string) (Record, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	u, ok := m.users[id]
	if !ok {
		return Record{}, ErrNotFound
	}
	u.Blocked = blocked
	m.users[id] = u
	action := "user.unblock.admin"
	if blocked {
		action = "user.block.admin"
		for hash, session := range m.sessions {
			if session.id == id {
				delete(m.sessions, hash)
			}
		}
	}
	m.audits = append(m.audits, actor+":"+id+":"+action)
	return u, nil
}
func (m *memoryStore) AuditLog(_ context.Context, limit, offset int) ([]AuditEntry, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	result := []AuditEntry{}
	for i := len(m.audits) - 1 - offset; i >= 0 && len(result) < limit; i-- {
		result = append(result, AuditEntry{ID: int64(i + 1), Action: m.audits[i]})
	}
	return result, nil
}
