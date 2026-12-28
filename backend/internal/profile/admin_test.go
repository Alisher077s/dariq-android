package profile

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestBlockUnblockAndAuditLog(t *testing.T) {
	vault, err := NewVault(bytes.Repeat([]byte{5}, 32))
	if err != nil {
		t.Fatal(err)
	}
	store := newMemory()
	srv, err := NewServer(store, vault)
	if err != nil {
		t.Fatal(err)
	}
	handler := srv.Handler()
	send := func(method, path, token string, body any) (int, string) {
		t.Helper()
		var data []byte
		if body != nil {
			data, _ = json.Marshal(body)
		}
		req := httptest.NewRequest(method, path, bytes.NewReader(data))
		if token != "" {
			req.Header.Set("Authorization", "Bearer "+token)
		}
		rec := httptest.NewRecorder()
		handler.ServeHTTP(rec, req)
		return rec.Code, rec.Body.String()
	}
	account := func(email, role string) (string, string) {
		t.Helper()
		record, err := srv.newRecord(email, "synthetic-strong-password", role,
			Profile{FirstName: "Test", LastName: "Account", ShareHealth: true, IIN: "000000000000"})
		if err != nil {
			t.Fatal(err)
		}
		if err = store.Create(context.Background(), record); err != nil {
			t.Fatal(err)
		}
		code, body := send("POST", "/api/v1/auth/login", "", map[string]string{"email": email, "password": "synthetic-strong-password"})
		if code != http.StatusOK {
			t.Fatalf("login %s: %d", email, code)
		}
		var result struct{ Token string }
		if err = json.Unmarshal([]byte(body), &result); err != nil {
			t.Fatal(err)
		}
		return record.ID, result.Token
	}
	adminID, adminToken := account("admin@example.test", "admin")
	otherAdminID, _ := account("second-admin@example.test", "admin")
	userID, userToken := account("user@example.test", "user")
	login := func(password string) (int, string) {
		return send("POST", "/api/v1/auth/login", "", map[string]string{"email": "user@example.test", "password": password})
	}

	for _, path := range []string{"/api/v1/admin/users/" + adminID + "/block", "/api/v1/admin/audit"} {
		method := "POST"
		if strings.HasSuffix(path, "audit") {
			method = "GET"
		}
		if code, _ := send(method, path, userToken, nil); code != http.StatusForbidden {
			t.Fatalf("user reached %s: %d", path, code)
		}
		if code, _ := send(method, path, "", nil); code != http.StatusUnauthorized {
			t.Fatalf("anonymous reached %s: %d", path, code)
		}
	}
	for _, id := range []string{adminID, otherAdminID} {
		if code, _ := send("POST", "/api/v1/admin/users/"+id+"/block", adminToken, nil); code != http.StatusForbidden {
			t.Fatalf("blocked an administrator: %d", code)
		}
	}
	if code, _ := send("POST", "/api/v1/admin/users/missing/block", adminToken, nil); code != http.StatusNotFound {
		t.Fatalf("unknown account: %d", code)
	}

	if code, _ := send("POST", "/api/v1/admin/users/"+userID+"/block", adminToken, nil); code != http.StatusOK {
		t.Fatalf("block: %d", code)
	}
	if code, _ := send("GET", "/api/v1/users/me", userToken, nil); code != http.StatusUnauthorized {
		t.Fatalf("session survived the block: %d", code)
	}
	if code, body := login("synthetic-strong-password"); code != http.StatusForbidden || !strings.Contains(body, "account blocked") {
		t.Fatalf("blocked login: %d %s", code, body)
	}
	// Without the password nothing reveals that the account is blocked.
	if code, body := login("wrong-synthetic-password"); code != http.StatusUnauthorized || strings.Contains(body, "blocked") {
		t.Fatalf("wrong password on a blocked account: %d %s", code, body)
	}

	if code, _ := send("POST", "/api/v1/admin/users/"+userID+"/unblock", adminToken, nil); code != http.StatusOK {
		t.Fatalf("unblock: %d", code)
	}
	if code, _ := login("synthetic-strong-password"); code != http.StatusOK {
		t.Fatalf("login after unblock: %d", code)
	}

	code, body := send("GET", "/api/v1/admin/audit", adminToken, nil)
	if code != http.StatusOK || !strings.Contains(body, "user.block.admin") || !strings.Contains(body, "user.unblock.admin") {
		t.Fatalf("audit log: %d %s", code, body)
	}
	if strings.Contains(body, "000000000000") {
		t.Fatal("audit log leaked profile data")
	}
}
