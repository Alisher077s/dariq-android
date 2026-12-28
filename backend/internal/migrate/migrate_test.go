package migrate

import (
	"context"
	"crypto/rand"
	"encoding/hex"
	"os"
	"sync"
	"testing"
	"testing/fstest"
	"time"

	"github.com/Alisher077s/dariq-android/backend/migrations"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

func openTestSchema(t *testing.T) (context.Context, *pgxpool.Pool) {
	t.Helper()
	url := os.Getenv("DARIQ_TEST_DATABASE_URL")
	if url == "" {
		t.Skip("set DARIQ_TEST_DATABASE_URL to run PostgreSQL migration tests")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 45*time.Second)
	t.Cleanup(cancel)

	root, err := pgxpool.New(ctx, url)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(root.Close)

	b := make([]byte, 8)
	if _, err := rand.Read(b); err != nil {
		t.Fatal(err)
	}
	name := "test_mig_" + hex.EncodeToString(b)
	ident := pgx.Identifier{name}.Sanitize()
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
	cfg.ConnConfig.RuntimeParams["search_path"] = name
	db, err := pgxpool.NewWithConfig(ctx, cfg)
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(db.Close)
	return ctx, db
}

func TestMigrationsCleanAndIdempotent(t *testing.T) {
	ctx, db := openTestSchema(t)

	applied, err := Up(ctx, db)
	if err != nil {
		t.Fatalf("clean migrate: %v", err)
	}
	if applied != len(All) {
		t.Fatalf("expected %d applied, got %d", len(All), applied)
	}
	if err := Ready(ctx, db); err != nil {
		t.Fatalf("ready check failed: %v", err)
	}

	appliedAgain, err := Up(ctx, db)
	if err != nil {
		t.Fatalf("repeat migrate: %v", err)
	}
	if appliedAgain != 0 {
		t.Fatalf("expected 0 applied on rerun, got %d", appliedAgain)
	}
}

func TestMigrationsUpgradeFromV1PreservesAccounts(t *testing.T) {
	ctx, db := openTestSchema(t)

	// Simulate existing DB with only migration 001 applied.
	if _, err := applyList(ctx, db, migrations.Files, All[:1]); err != nil {
		t.Fatalf("apply v1: %v", err)
	}
	if _, err := db.Exec(ctx, `
		INSERT INTO users(id, email, role, password_hash, profile_cipher)
		VALUES('legacy-user-1', 'legacy@example.test', 'user', '\x01'::bytea, '\x02'::bytea)
	`); err != nil {
		t.Fatalf("seed legacy user: %v", err)
	}
	if err := Ready(ctx, db); err == nil {
		t.Fatal("expected ready check to fail on v1 schema")
	}

	applied, err := Up(ctx, db)
	if err != nil {
		t.Fatalf("upgrade from v1: %v", err)
	}
	if applied != len(All)-1 {
		t.Fatalf("expected %d new migrations, got %d", len(All)-1, applied)
	}
	if err := Ready(ctx, db); err != nil {
		t.Fatalf("ready after upgrade: %v", err)
	}

	var email string
	if err := db.QueryRow(ctx, "SELECT email FROM users WHERE id='legacy-user-1'").Scan(&email); err != nil || email != "legacy@example.test" {
		t.Fatalf("legacy account lost: email=%q err=%v", email, err)
	}
	var blocked bool
	if err := db.QueryRow(ctx, "SELECT blocked FROM users WHERE id='legacy-user-1'").Scan(&blocked); err != nil || blocked {
		t.Fatalf("existing account must stay unblocked: %v %v", blocked, err)
	}
}

func TestMigrationsConcurrent(t *testing.T) {
	ctx, db := openTestSchema(t)

	var wg sync.WaitGroup
	errs := make(chan error, 4)
	for i := 0; i < 4; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			_, err := Up(ctx, db)
			errs <- err
		}()
	}
	wg.Wait()
	close(errs)
	for err := range errs {
		if err != nil {
			t.Fatalf("concurrent migration failed: %v", err)
		}
	}
	if err := Ready(ctx, db); err != nil {
		t.Fatalf("ready after concurrent migrate: %v", err)
	}
}

func TestMigrationsRollbackOnError(t *testing.T) {
	ctx, db := openTestSchema(t)

	fsys := fstest.MapFS{
		"001_ok.sql":   {Data: []byte("CREATE TABLE t_ok(id int PRIMARY KEY);")},
		"002_fail.sql": {Data: []byte("CREATE TABLE t_bad(id int); INVALID SQL HERE;")},
	}
	list := []Migration{
		{Version: 1, File: "001_ok.sql"},
		{Version: 2, File: "002_fail.sql"},
	}
	if _, err := applyList(ctx, db, fsys, list); err == nil {
		t.Fatal("expected failing migration to return error")
	}

	var exists bool
	if err := db.QueryRow(ctx, "SELECT EXISTS(SELECT 1 FROM pg_tables WHERE schemaname = current_schema() AND tablename = 't_ok')").Scan(&exists); err != nil {
		t.Fatal(err)
	}
	if exists {
		t.Fatal("expected t_ok to be rolled back when migration 2 failed")
	}
}
