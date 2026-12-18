package profile

import (
	"bytes"
	"context"
	"os"
	"testing"
	"time"

	"github.com/Alisher077s/dariq-android/backend/migrations"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

func TestPostgresStore(t *testing.T) {
	url := os.Getenv("DARIQ_TEST_DATABASE_URL")
	if url == "" {
		t.Skip("set DARIQ_TEST_DATABASE_URL to run PostgreSQL integration tests")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 45*time.Second)
	defer cancel()
	root, err := pgxpool.New(ctx, url)
	if err != nil {
		t.Fatal(err)
	}
	defer root.Close()
	id, err := NewID()
	if err != nil {
		t.Fatal(err)
	}
	schema := pgx.Identifier{"test_dariq_" + id}.Sanitize()
	if _, err = root.Exec(ctx, "CREATE SCHEMA "+schema); err != nil {
		t.Fatal(err)
	}
	defer func() {
		cleanup, stop := context.WithTimeout(context.Background(), 10*time.Second)
		defer stop()
		if _, err := root.Exec(cleanup, "DROP SCHEMA "+schema+" CASCADE"); err != nil {
			t.Errorf("cleanup: %v", err)
		}
	}()
	cfg, err := pgxpool.ParseConfig(url)
	if err != nil {
		t.Fatal(err)
	}
	cfg.ConnConfig.RuntimeParams["search_path"] = "test_dariq_" + id
	db, err := pgxpool.NewWithConfig(ctx, cfg)
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()
	sql, err := migrations.Files.ReadFile("001_initial.sql")
	if err != nil {
		t.Fatal(err)
	}
	if _, err = db.Exec(ctx, string(sql)); err != nil {
		t.Fatal(err)
	}
	vault, err := NewVault(bytes.Repeat([]byte{3}, 32))
	if err != nil {
		t.Fatal(err)
	}
	data, err := vault.Seal(id, Profile{FirstName: "Test", LastName: "User"})
	if err != nil {
		t.Fatal(err)
	}
	store := &Postgres{DB: db}
	record := Record{ID: id, Email: "test@example.test", Role: "user", PasswordHash: []byte("test-hash"), Ciphertext: data}
	if err = store.Create(ctx, record); err != nil {
		t.Fatal(err)
	}
	if err = store.Create(ctx, record); err != ErrConflict {
		t.Fatalf("duplicate: %v", err)
	}
	token := TokenHash("test-token")
	if err = store.Session(ctx, token, id, time.Now().Add(time.Hour)); err != nil {
		t.Fatal(err)
	}
	if _, err = store.SessionUser(ctx, token, time.Now()); err != nil {
		t.Fatal(err)
	}
	updated, err := store.Update(ctx, id, 1, data, id, "profile.update.self")
	if err != nil || updated.Version != 2 {
		t.Fatalf("update: %v, version %d", err, updated.Version)
	}
	if _, err = store.Update(ctx, id, 1, data, id, "profile.update.self"); err != ErrConflict {
		t.Fatalf("stale update: %v", err)
	}
	var count int
	if err = db.QueryRow(ctx, "SELECT count(*) FROM audit_events").Scan(&count); err != nil || count != 1 {
		t.Fatalf("audit: %d, %v", count, err)
	}
	if err = store.DeleteSession(ctx, token); err != nil {
		t.Fatal(err)
	}
	if _, err = store.SessionUser(ctx, token, time.Now()); err != ErrNotFound {
		t.Fatalf("revocation: %v", err)
	}
}
