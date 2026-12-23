package sync_test

import (
	"bytes"
	"encoding/json"
	"testing"

	syncapi "github.com/Alisher077s/dariq-android/backend/internal/sync"
)

func recoveryPush(t *testing.T, env *testEnv, ops ...map[string]any) (int, syncapi.Response) {
	t.Helper()
	code, raw := env.call("POST", "/api/v1/sync", env.tokenA, map[string]any{"operations": ops})
	var response syncapi.Response
	if code == 200 {
		if err := json.Unmarshal(raw, &response); err != nil {
			t.Fatal(err)
		}
	}
	return code, response
}
func recoveryMed(t *testing.T, id, source string) map[string]any {
	return map[string]any{"operationId": mustUUID(t), "entityType": "medicine", "entityId": id, "baseVersion": 0, "deleted": false, "payload": map[string]any{"name": "Synthetic", "sourceMedicineId": source}}
}
func TestCursorAfterCloudWipe(t *testing.T) {
	env := setupEnv(t)
	env.enableConsent(env.tokenA)
	code, result := recoveryPush(t, env, recoveryMed(t, mustUUID(t), "source-a"))
	if code != 200 || len(result.Results) != 1 || result.Results[0].Status != "applied" {
		t.Fatal(code, result)
	}
	_, raw := env.call("GET", "/api/v1/sync/changes", env.tokenA, nil)
	var page syncapi.ChangesResponse
	if err := json.Unmarshal(raw, &page); err != nil {
		t.Fatal(err)
	}
	if c, b := env.call("DELETE", "/api/v1/sync/data", env.tokenA, nil); c != 200 {
		t.Fatal(c, string(b))
	}
	code, result = recoveryPush(t, env, recoveryMed(t, mustUUID(t), "source-b"))
	if code != 200 || len(result.Results) != 1 || result.Results[0].Status != "applied" {
		t.Fatal(code, result)
	}
	code, raw = env.call("GET", "/api/v1/sync/changes?cursor="+page.NextCursor, env.tokenA, nil)
	var next syncapi.ChangesResponse
	if err := json.Unmarshal(raw, &next); err != nil {
		t.Fatal(err)
	}
	if code != 410 {
		t.Fatalf("old cursor must expire after wipe: HTTP %d", code)
	}
	code, raw = env.call("GET", "/api/v1/sync/changes", env.tokenA, nil)
	if code != 200 {
		t.Fatalf("fresh cursor: HTTP %d %s", code, raw)
	}
	if err := json.Unmarshal(raw, &next); err != nil || len(next.Changes) != 1 {
		t.Fatalf("fresh stream: %+v, %v", next, err)
	}
}
func TestDuplicateSourceDoesNotAbortTransaction(t *testing.T) {
	env := setupEnv(t)
	env.enableConsent(env.tokenA)
	code, res := recoveryPush(t, env, recoveryMed(t, mustUUID(t), "same-source"))
	if code != 200 || len(res.Results) != 1 || res.Results[0].Status != "applied" {
		t.Fatal(code, res)
	}
	code, res = recoveryPush(t, env,
		recoveryMed(t, mustUUID(t), "same-source"),
		recoveryMed(t, mustUUID(t), "other-source"))
	if code != 200 || len(res.Results) != 2 || res.Results[0].Code != "DUPLICATE_SOURCE" || res.Results[1].Status != "applied" {
		t.Fatalf("expected duplicate rejection followed by success, got HTTP %d %+v", code, res)
	}
}
func TestConflictReplayPreservesSnapshot(t *testing.T) {
	env := setupEnv(t)
	env.enableConsent(env.tokenA)
	id := mustUUID(t)
	code, res := recoveryPush(t, env, recoveryMed(t, id, "source-a"))
	if code != 200 || len(res.Results) != 1 || res.Results[0].Status != "applied" {
		t.Fatal(code, res)
	}
	op := recoveryMed(t, id, "source-a")
	code, res = recoveryPush(t, env, op)
	if code != 200 || len(res.Results) != 1 || res.Results[0].Status != "conflict" || len(res.Results[0].ServerPayload) == 0 {
		t.Fatal(code, res)
	}
	original := append([]byte(nil), res.Results[0].ServerPayload...)
	var ciphertext []byte
	var storedJSON string
	if err := env.db.QueryRow(env.ctx, "SELECT server_payload_cipher, result_json::text FROM sync_operations WHERE user_id=$1 AND operation_id=$2::uuid", env.userA, op["operationId"]).Scan(&ciphertext, &storedJSON); err != nil {
		t.Fatal(err)
	}
	if len(ciphertext) == 0 || bytes.Contains(ciphertext, []byte("Synthetic")) || bytes.Contains([]byte(storedJSON), []byte("Synthetic")) {
		t.Fatal("conflict snapshot must be encrypted")
	}
	code, res = recoveryPush(t, env, op)
	if code != 200 || len(res.Results) != 1 || string(res.Results[0].ServerPayload) != string(original) || !res.Results[0].Replayed {
		t.Fatalf("replayed conflict has no server payload: HTTP %d %+v", code, res)
	}
}
