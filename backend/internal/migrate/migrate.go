package migrate

import (
	"context"
	"fmt"
	"io/fs"

	"github.com/Alisher077s/dariq-android/backend/migrations"
	"github.com/jackc/pgx/v5/pgxpool"
)

// Migration defines a versioned SQL migration script embedded in migrations.Files.
type Migration struct {
	Version int
	File    string
}

// All returns the ordered list of schema migrations.
// Never edit an already-applied migration; append a new version instead.
var All = []Migration{
	{Version: 1, File: "001_initial.sql"},
	{Version: 2, File: "002_sync_consent_and_metadata.sql"},
	{Version: 3, File: "003_medicines_and_favorites.sql"},
	{Version: 4, File: "004_schedules_and_dose_logs.sql"},
	{Version: 5, File: "005_sync_operations_and_changes.sql"},
	{Version: 6, File: "006_sync_recovery.sql"},
	{Version: 7, File: "007_account_block.sql"},
}

// LatestVersion is the highest schema migration version required by this binary.
const LatestVersion = 7

const advisoryLockID int64 = 78230491

// Up applies all pending migrations inside one transaction protected by an advisory lock.
func Up(ctx context.Context, db *pgxpool.Pool) (applied int, err error) {
	return applyList(ctx, db, migrations.Files, All)
}

// applyList allows tests to inject failing SQL migrations to verify rollback behavior.
func applyList(ctx context.Context, db *pgxpool.Pool, fsys fs.FS, list []Migration) (int, error) {
	tx, err := db.Begin(ctx)
	if err != nil {
		return 0, fmt.Errorf("begin migration tx: %w", err)
	}
	defer tx.Rollback(ctx)

	if _, err = tx.Exec(ctx, "SELECT pg_advisory_xact_lock($1)", advisoryLockID); err != nil {
		return 0, fmt.Errorf("acquire migration lock: %w", err)
	}
	if _, err = tx.Exec(ctx, "CREATE TABLE IF NOT EXISTS schema_migrations(version integer PRIMARY KEY)"); err != nil {
		return 0, fmt.Errorf("ensure schema_migrations: %w", err)
	}

	applied := 0
	for _, m := range list {
		var exists bool
		if err = tx.QueryRow(ctx, "SELECT EXISTS(SELECT 1 FROM schema_migrations WHERE version=$1)", m.Version).Scan(&exists); err != nil {
			return 0, fmt.Errorf("check migration %d: %w", m.Version, err)
		}
		if exists {
			continue
		}
		sqlBytes, err := fs.ReadFile(fsys, m.File)
		if err != nil {
			return 0, fmt.Errorf("read migration %d (%s): %w", m.Version, m.File, err)
		}
		if _, err = tx.Exec(ctx, string(sqlBytes)); err != nil {
			return 0, fmt.Errorf("execute migration %d (%s): %w", m.Version, m.File, err)
		}
		if _, err = tx.Exec(ctx, "INSERT INTO schema_migrations(version) VALUES($1)", m.Version); err != nil {
			return 0, fmt.Errorf("record migration %d: %w", m.Version, err)
		}
		applied++
	}
	if err = tx.Commit(ctx); err != nil {
		return 0, fmt.Errorf("commit migrations: %w", err)
	}
	return applied, nil
}

// Ready verifies that the database has all migrations up to LatestVersion applied.
func Ready(ctx context.Context, db *pgxpool.Pool) error {
	var count int
	if err := db.QueryRow(ctx, "SELECT count(*) FROM schema_migrations WHERE version >= 1 AND version <= $1", LatestVersion).Scan(&count); err != nil {
		return err
	}
	if count < len(All) {
		return fmt.Errorf("schema not ready: %d/%d migrations applied", count, len(All))
	}
	return nil
}
