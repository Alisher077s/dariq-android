package main

import (
	"context"
	"log"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/config"
	"github.com/Alisher077s/dariq-android/backend/migrations"
)

func main() {
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	db, err := config.Database(ctx)
	if err != nil {
		log.Fatal(err)
	}
	defer db.Close()
	tx, err := db.Begin(ctx)
	if err != nil {
		log.Fatal(err)
	}
	defer tx.Rollback(ctx)
	if _, err = tx.Exec(ctx, "SELECT pg_advisory_xact_lock(78230491)"); err != nil {
		log.Fatal(err)
	}
	if _, err = tx.Exec(ctx, "CREATE TABLE IF NOT EXISTS schema_migrations(version integer PRIMARY KEY)"); err != nil {
		log.Fatal(err)
	}
	var exists bool
	if err = tx.QueryRow(ctx, "SELECT EXISTS(SELECT 1 FROM schema_migrations WHERE version=1)").Scan(&exists); err != nil {
		log.Fatal(err)
	}
	if !exists {
		sql, err := migrations.Files.ReadFile("001_initial.sql")
		if err != nil {
			log.Fatal(err)
		}
		if _, err = tx.Exec(ctx, string(sql)); err != nil {
			log.Fatal(err)
		}
		if _, err = tx.Exec(ctx, "INSERT INTO schema_migrations(version) VALUES(1)"); err != nil {
			log.Fatal(err)
		}
	}
	if err = tx.Commit(ctx); err != nil {
		log.Fatal(err)
	}
	log.Print("Migrations complete")
}
