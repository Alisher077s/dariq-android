package sync_test

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	stdsync "sync"
	"testing"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/crypto"
	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
	"github.com/Alisher077s/dariq-android/backend/internal/metrics"
	"github.com/Alisher077s/dariq-android/backend/internal/migrate"
	"github.com/Alisher077s/dariq-android/backend/internal/profile"
	"github.com/Alisher077s/dariq-android/backend/internal/server"
	syncapi "github.com/Alisher077s/dariq-android/backend/internal/sync"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

type testEnv struct {
	t      *testing.T
	ctx    context.Context
	db     *pgxpool.Pool
	sync   *syncapi.Postgres
	router http.Handler
	tokenA string
	userA  string
	tokenB string
	userB  string
}

func setupEnv(t *testing.T) *testEnv {
	t.Helper()
	url := os.Getenv("DARIQ_TEST_DATABASE_URL")
	if url == "" {
		t.Skip("set DARIQ_TEST_DATABASE_URL to run PostgreSQL sync integration tests")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Second)
	t.Cleanup(cancel)

	root, err := pgxpool.New(ctx, url)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(root.Close)

	randID, err := profile.NewID()
	if err != nil {
		t.Fatal(err)
	}
	schemaName := "test_sync_" + randID
	ident := pgx.Identifier{schemaName}.Sanitize()
	if _, err := root.Exec(ctx, "CREATE SCHEMA "+ident); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() {
		cleanup, stop := context.WithTimeout(context.Background(), 10*time.Second)
		defer stop()
		_, _ = root.Exec(cleanup, "DROP SCHEMA "+ident+" CASCADE")
	})

	cfg, err := pgxpool.ParseConfig(url)
	if err != nil {
		t.Fatal(err)
	}
	cfg.ConnConfig.RuntimeParams["search_path"] = schemaName
	cfg.MaxConns = 12
	db, err := pgxpool.NewWithConfig(ctx, cfg)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(db.Close)

	if _, err := migrate.Up(ctx, db); err != nil {
		t.Fatalf("migrate: %v", err)
	}

	vault, err := profile.NewVault(bytes.Repeat([]byte{0x12}, 32))
	if err != nil {
		t.Fatal(err)
	}
	cipher, err := crypto.NewEnvelopeCipher(bytes.Repeat([]byte{0x34}, 32))
	if err != nil {
		t.Fatal(err)
	}
	cursor, err := syncapi.NewCursorCodec(bytes.Repeat([]byte{0x56}, 32))
	if err != nil {
		t.Fatal(err)
	}

	counters := &metrics.Counters{}
	pStore := &profile.Postgres{DB: db}
	pSrv, err := profile.NewServer(pStore, vault)
	if err != nil {
		t.Fatal(err)
	}
	pSrv.SetMetrics(counters)

	sStore := &syncapi.Postgres{DB: db, Cipher: cipher, Cursor: cursor}
	router := server.NewRouter(server.Dependencies{
		Profile:   pSrv,
		Sync:      sStore,
		ReadyPing: func(c context.Context) error { return migrate.Ready(c, db) },
		Metrics:   counters,
		Limiter:   httputil.NewLimiter(time.Minute, 1024),
	})

	env := &testEnv{t: t, ctx: ctx, db: db, sync: sStore, router: router}
	env.tokenA, env.userA = env.register("alice@example.test", "Alice", "Synthetic")
	env.tokenB, env.userB = env.register("bob@example.test", "Bob", "Synthetic")
	return env
}

func (e *testEnv) call(method, path, token string, body any) (int, []byte) {
	e.t.Helper()
	var buf []byte
	if body != nil {
		switch v := body.(type) {
		case []byte:
			buf = v
		case string:
			buf = []byte(v)
		default:
			var err error
			buf, err = json.Marshal(body)
			if err != nil {
				e.t.Fatal(err)
			}
		}
	}
	req := httptest.NewRequest(method, path, bytes.NewReader(buf))
	if token != "" {
		req.Header.Set("Authorization", "Bearer "+token)
	}
	req.RemoteAddr = "127.0.0.1:12345"
	rec := httptest.NewRecorder()
	e.router.ServeHTTP(rec, req)
	return rec.Code, rec.Body.Bytes()
}

func (e *testEnv) register(email, first, last string) (string, string) {
	e.t.Helper()
	code, raw := e.call("POST", "/api/v1/auth/register", "", map[string]any{
		"email":    email,
		"password": "synthetic-long-password-1",
		"profile":  map[string]any{"firstName": first, "lastName": last, "shareHealth": false},
	})
	if code != 200 {
		e.t.Fatalf("register %s failed: %d %s", email, code, raw)
	}
	var out struct {
		Token string `json:"token"`
		User  struct {
			ID string `json:"id"`
		} `json:"user"`
	}
	if err := json.Unmarshal(raw, &out); err != nil {
		e.t.Fatal(err)
	}
	return out.Token, out.User.ID
}

func (e *testEnv) enableConsent(token string) {
	e.t.Helper()
	code, raw := e.call("PUT", "/api/v1/sync/consent", token, map[string]any{"enabled": true})
	if code != 200 {
		e.t.Fatalf("enable consent: %d %s", code, raw)
	}
}

func mustUUID(t *testing.T) string {
	t.Helper()
	id, err := httputil.NewUUID()
	if err != nil {
		t.Fatal(err)
	}
	return id
}

func TestSyncConsentAuthAndDeletion(t *testing.T) {
	env := setupEnv(t)

	// Unauthenticated requests return 401.
	if code, _ := env.call("GET", "/api/v1/schedules", "", nil); code != 401 {
		t.Fatalf("expected 401 unauthenticated, got %d", code)
	}
	if code, _ := env.call("POST", "/api/v1/sync", "", `{"operations":[]}`); code != 401 {
		t.Fatalf("expected 401 sync unauthenticated, got %d", code)
	}

	// Ready probe checks latest schema version.
	if code, raw := env.call("GET", "/readyz", "", nil); code != 200 {
		t.Fatalf("readyz failed: %d %s", code, raw)
	}

	// Sync is blocked before explicit consent (even if profile exists).
	medID := mustUUID(t)
	if code, _ := env.call("POST", "/api/v1/medicines", env.tokenA, map[string]any{
		"id": medID, "name": "Synthetic Tablet",
	}); code != 403 {
		t.Fatalf("expected 403 without consent, got %d", code)
	}
	if code, _ := env.call("GET", "/api/v1/sync/changes", env.tokenA, nil); code != 403 {
		t.Fatalf("expected 403 changes without consent, got %d", code)
	}

	env.enableConsent(env.tokenA)
	if code, raw := env.call("POST", "/api/v1/medicines", env.tokenA, map[string]any{
		"id": medID, "name": "Synthetic Secret Med", "generic": "TestComp",
	}); code != 201 {
		t.Fatalf("create med failed: %d %s", code, raw)
	}

	// Verify encryption at rest: raw PostgreSQL column must NOT contain plaintext name!
	var cipherRaw []byte
	if err := env.db.QueryRow(env.ctx, "SELECT payload_cipher FROM personal_medicines WHERE id=$1::uuid", medID).Scan(&cipherRaw); err != nil {
		t.Fatal(err)
	}
	if bytes.Contains(cipherRaw, []byte("Synthetic Secret Med")) {
		t.Fatal("plaintext medicine name found in PostgreSQL payload_cipher!")
	}

	// Revoke consent AND delete cloud data.
	if code, raw := env.call("PUT", "/api/v1/sync/consent", env.tokenA, map[string]any{
		"enabled": false, "deleteCloudData": true,
	}); code != 200 {
		t.Fatalf("revoke consent failed: %d %s", code, raw)
	}
	var count int
	if err := env.db.QueryRow(env.ctx, "SELECT count(*) FROM personal_medicines WHERE user_id=$1", env.userA).Scan(&count); err != nil || count != 0 {
		t.Fatalf("expected cloud data wiped, got count=%d err=%v", count, err)
	}
	if code, _ := env.call("GET", "/api/v1/sync/changes", env.tokenA, nil); code != 403 {
		t.Fatalf("expected 403 after consent revoked, got %d", code)
	}
}

func TestSyncFullFlowConflictsIdempotencyAndHistory(t *testing.T) {
	env := setupEnv(t)
	env.enableConsent(env.tokenA)

	// Exact contract UUIDs & structure from docs/team-plan/CONTRACT.md.
	medID := "93f37a2a-62f8-47c1-8933-e2cc986174aa"
	schedID := "a11ca360-a6e8-43ea-919c-72ecb77d8e1b"
	opSched := "7dd20927-1f69-4bf6-bca8-3bcd46eaf334"

	// 1. Push medicine + CONTRACT.md schedule + favorite in one batch.
	batch := map[string]any{
		"operations": []map[string]any{
			{
				"operationId": mustUUID(t),
				"entityType":  "medicine",
				"entityId":    medID,
				"baseVersion": 0,
				"deleted":     false,
				"payload":     map[string]any{"name": "Example Med", "sourceMedicineId": "fda-synth-001"},
			},
			{
				"operationId": opSched,
				"entityType":  "schedule",
				"entityId":    schedID,
				"baseVersion": 0,
				"deleted":     false,
				"payload": map[string]any{
					"medicineId": medID,
					"dosageText": "Тестовая запись",
					"hour":       9,
					"minute":     0,
					"weekdays":   []int{1},
					"startDate":  "2026-12-21",
					"endDate":    nil,
					"enabled":    true,
					"zoneId":     "Asia/Almaty",
				},
			},
		},
	}
	code, raw := env.call("POST", "/api/v1/sync", env.tokenA, batch)
	if code != 200 {
		t.Fatalf("batch push: %d %s", code, raw)
	}
	var resp syncapi.Response
	if err := json.Unmarshal(raw, &resp); err != nil {
		t.Fatal(err)
	}
	if len(resp.Results) != 2 || resp.Results[0].Status != "applied" || resp.Results[1].Status != "applied" {
		t.Fatalf("expected both applied, got %+v", resp.Results)
	}

	// Verify dosageText is NOT stored in plaintext in PostgreSQL!
	var schedCipher []byte
	if err := env.db.QueryRow(env.ctx, "SELECT payload_cipher FROM schedules WHERE id=$1::uuid", schedID).Scan(&schedCipher); err != nil {
		t.Fatal(err)
	}
	if bytes.Contains(schedCipher, []byte("Тестовая запись")) {
		t.Fatal("plaintext dosageText leaked into schedules.payload_cipher!")
	}

	// 2. Replay same operationId with identical content -> replayed=true, no duplicate!
	replayBatch := map[string]any{"operations": []map[string]any{batch["operations"].([]map[string]any)[1]}}
	code, raw = env.call("POST", "/api/v1/sync", env.tokenA, replayBatch)
	if code != 200 {
		t.Fatalf("replay: %d %s", code, raw)
	}
	_ = json.Unmarshal(raw, &resp)
	if !resp.Results[0].Replayed || resp.Results[0].Status != "applied" || resp.Results[0].Version != 1 {
		t.Fatalf("expected replayed applied v1, got %+v", resp.Results[0])
	}

	// 3. Replay same operationId with DIFFERENT payload -> rejected OPERATION_MISMATCH!
	mismatch := map[string]any{
		"operations": []map[string]any{
			{
				"operationId": opSched,
				"entityType":  "schedule",
				"entityId":    schedID,
				"baseVersion": 0,
				"deleted":     false,
				"payload": map[string]any{
					"medicineId": medID, "dosageText": "TAMPERED", "hour": 10, "minute": 0,
					"weekdays": []int{1}, "startDate": "2026-12-21", "endDate": nil, "enabled": true, "zoneId": "Asia/Almaty",
				},
			},
		},
	}
	code, raw = env.call("POST", "/api/v1/sync", env.tokenA, mismatch)
	if code != 200 {
		t.Fatalf("mismatch call: %d %s", code, raw)
	}
	_ = json.Unmarshal(raw, &resp)
	if resp.Results[0].Status != "rejected" || resp.Results[0].Code != "OPERATION_MISMATCH" {
		t.Fatalf("expected OPERATION_MISMATCH, got %+v", resp.Results[0])
	}

	// 4. Two clients update the same schedule: Client 1 succeeds (v2), Client 2 conflicts (stale baseVersion=1)!
	updateV2 := map[string]any{
		"operations": []map[string]any{
			{
				"operationId": mustUUID(t), "entityType": "schedule", "entityId": schedID, "baseVersion": 1, "deleted": false,
				"payload": map[string]any{
					"medicineId": medID, "dosageText": "Updated by device 1", "hour": 9, "minute": 30,
					"weekdays": []int{1, 3}, "startDate": "2026-12-21", "endDate": nil, "enabled": true, "zoneId": "Asia/Almaty",
				},
			},
			{
				"operationId": mustUUID(t), "entityType": "schedule", "entityId": schedID, "baseVersion": 1, "deleted": false,
				"payload": map[string]any{
					"medicineId": medID, "dosageText": "Stale device 2", "hour": 12, "minute": 0,
					"weekdays": []int{2}, "startDate": "2026-12-21", "endDate": nil, "enabled": true, "zoneId": "Asia/Almaty",
				},
			},
		},
	}
	code, raw = env.call("POST", "/api/v1/sync", env.tokenA, updateV2)
	if code != 200 {
		t.Fatalf("conflict batch: %d %s", code, raw)
	}
	_ = json.Unmarshal(raw, &resp)
	if resp.Results[0].Status != "applied" || resp.Results[0].Version != 2 {
		t.Fatalf("device 1 should apply v2: %+v", resp.Results[0])
	}
	if resp.Results[1].Status != "conflict" || resp.Results[1].ServerVersion != 2 || len(resp.Results[1].ServerPayload) == 0 {
		t.Fatalf("device 2 must conflict with serverPayload: %+v", resp.Results[1])
	}

	// 5. Dose log idempotency + history preserved after schedule soft-delete!
	logAt := "2026-12-22T04:00:00Z"
	if code, raw = env.call("POST", "/api/v1/dose-logs", env.tokenA, map[string]any{
		"scheduleId": schedID, "scheduledAt": logAt, "status": "taken",
	}); code != 200 {
		t.Fatalf("dose log 1: %d %s", code, raw)
	}
	// Repeat same event -> no duplicate!
	if code, raw = env.call("POST", "/api/v1/dose-logs", env.tokenA, map[string]any{
		"scheduleId": schedID, "scheduledAt": logAt, "status": "taken",
	}); code != 200 {
		t.Fatalf("dose log 2: %d %s", code, raw)
	}
	var logCount int
	if err := env.db.QueryRow(env.ctx, "SELECT count(*) FROM dose_logs WHERE user_id=$1", env.userA).Scan(&logCount); err != nil || logCount != 1 {
		t.Fatalf("expected 1 deduplicated dose log, got %d err=%v", logCount, err)
	}

	// Soft-delete schedule -> dose log MUST STILL EXIST!
	if code, raw = env.call("DELETE", "/api/v1/schedules/"+schedID+"?version=2", env.tokenA, nil); code != 200 {
		t.Fatalf("delete schedule: %d %s", code, raw)
	}
	if code, raw = env.call("GET", "/api/v1/dose-logs?from=2026-12-01T00:00:00Z&to=2026-12-31T23:59:59Z", env.tokenA, nil); code != 200 {
		t.Fatalf("list dose logs after schedule delete: %d %s", code, raw)
	}
	var logsList struct {
		DoseLogs []any `json:"doseLogs"`
	}
	_ = json.Unmarshal(raw, &logsList)
	if len(logsList.DoseLogs) != 1 {
		t.Fatalf("dose log history lost after schedule delete! body=%s", raw)
	}

	// 6. Paginate sync/changes across all events including tombstone.
	cursor := ""
	seenSeq := []int64{}
	sawTombstone := false
	for {
		path := "/api/v1/sync/changes?limit=2"
		if cursor != "" {
			path += "&cursor=" + cursor
		}
		code, raw = env.call("GET", path, env.tokenA, nil)
		if code != 200 {
			t.Fatalf("changes page: %d %s", code, raw)
		}
		var page syncapi.ChangesResponse
		if err := json.Unmarshal(raw, &page); err != nil {
			t.Fatal(err)
		}
		for _, ch := range page.Changes {
			seenSeq = append(seenSeq, ch.Seq)
			if ch.EntityType == "schedule" && ch.EntityID == schedID && ch.Deleted {
				sawTombstone = true
			}
		}
		cursor = page.NextCursor
		if !page.HasMore {
			break
		}
	}
	if !sawTombstone || len(seenSeq) < 5 {
		t.Fatalf("expected >=5 events including tombstone, got seq=%v tombstone=%v", seenSeq, sawTombstone)
	}
	for i := 1; i < len(seenSeq); i++ {
		if seenSeq[i] != seenSeq[i-1]+1 {
			t.Fatalf("sequence gap or out-of-order: %v", seenSeq)
		}
	}

	// 7. Compacting changes expires old cursors (410 Gone with resetRequired=true).
	if err := env.sync.CompactChangesBefore(env.ctx, env.userA, 2); err != nil {
		t.Fatal(err)
	}
	if code, raw = env.call("GET", "/api/v1/sync/changes", env.tokenA, nil); code != http.StatusGone {
		t.Fatalf("expected 410 for expired initial cursor, got %d %s", code, raw)
	}
}

func TestCrossAccountIsolationAndFavorites(t *testing.T) {
	env := setupEnv(t)
	env.enableConsent(env.tokenA)
	env.enableConsent(env.tokenB)

	medA := mustUUID(t)
	if code, raw := env.call("POST", "/api/v1/medicines", env.tokenA, map[string]any{
		"id": medA, "name": "Alice Only Med",
	}); code != 201 {
		t.Fatalf("medA create: %d %s", code, raw)
	}

	// Bob cannot read, delete, favorite, or schedule Alice's medicine.
	if code, _ := env.call("GET", "/api/v1/medicines/"+medA, env.tokenB, nil); code != 404 {
		t.Fatalf("bob read alice med: %d", code)
	}
	if code, _ := env.call("DELETE", "/api/v1/medicines/"+medA, env.tokenB, nil); code != 404 {
		t.Fatalf("bob delete alice med: %d", code)
	}
	if code, _ := env.call("POST", "/api/v1/favorites", env.tokenB, map[string]any{"medicineId": medA}); code != 404 {
		t.Fatalf("bob favorite alice med: %d", code)
	}
	if code, _ := env.call("POST", "/api/v1/schedules", env.tokenB, map[string]any{
		"medicineId": medA, "dosageText": "X", "hour": 8, "minute": 0,
		"weekdays": []int{1}, "startDate": "2026-12-21", "zoneId": "Asia/Almaty",
	}); code != 404 {
		t.Fatalf("bob schedule alice med: %d", code)
	}

	// Bob cannot use Alice's cursor.
	code, raw := env.call("GET", "/api/v1/sync/changes", env.tokenA, nil)
	if code != 200 {
		t.Fatalf("alice changes: %d %s", code, raw)
	}
	var alicePage syncapi.ChangesResponse
	_ = json.Unmarshal(raw, &alicePage)
	if code, _ := env.call("GET", "/api/v1/sync/changes?cursor="+alicePage.NextCursor, env.tokenB, nil); code != 400 {
		t.Fatalf("bob using alice cursor must fail 400, got %d", code)
	}

	// Favorite idempotent add & delete for Alice.
	code, raw = env.call("POST", "/api/v1/favorites", env.tokenA, map[string]any{"medicineId": medA})
	if code != 201 {
		t.Fatalf("fav 1: %d %s", code, raw)
	}
	var fav1 struct {
		ID string `json:"id"`
	}
	_ = json.Unmarshal(raw, &fav1)
	code, raw = env.call("POST", "/api/v1/favorites", env.tokenA, map[string]any{"medicineId": medA})
	if code != 201 {
		t.Fatalf("fav 2: %d %s", code, raw)
	}
	var fav2 struct {
		ID string `json:"id"`
	}
	_ = json.Unmarshal(raw, &fav2)
	if fav1.ID != fav2.ID {
		t.Fatalf("repeat favorite must return same id, got %s vs %s", fav1.ID, fav2.ID)
	}
}

func TestConcurrentSyncWritesSameAccount(t *testing.T) {
	env := setupEnv(t)
	env.enableConsent(env.tokenA)

	const workers = 10
	var wg stdsync.WaitGroup
	errs := make(chan error, workers)
	for i := 0; i < workers; i++ {
		wg.Add(1)
		go func(i int) {
			defer wg.Done()
			medID, _ := httputil.NewUUID()
			opID, _ := httputil.NewUUID()
			payload, _ := json.Marshal(map[string]any{"name": "Concurrent Med"})
			res, err := env.sync.ApplyBatch(env.ctx, env.userA, []syncapi.Operation{
				{OperationID: opID, EntityType: syncapi.EntityMedicine, EntityID: medID, BaseVersion: 0, Payload: payload},
			})
			if err != nil {
				errs <- err
				return
			}
			if len(res) != 1 || res[0].Status != syncapi.StatusApplied {
				errs <- syncapi.ErrConflict
			}
		}(i)
	}
	wg.Wait()
	close(errs)
	for err := range errs {
		if err != nil {
			t.Fatalf("concurrent write error: %v", err)
		}
	}

	var count int
	var maxSeq int64
	if err := env.db.QueryRow(env.ctx, "SELECT count(*), max(seq) FROM sync_changes WHERE user_id=$1", env.userA).Scan(&count, &maxSeq); err != nil {
		t.Fatal(err)
	}
	if count != workers || maxSeq != workers {
		t.Fatalf("expected contiguous %d events, got count=%d maxSeq=%d", workers, count, maxSeq)
	}
}
