package main

import (
	"context"
	"log"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/config"
	"github.com/Alisher077s/dariq-android/backend/internal/migrate"
)

func main() {
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	db, err := config.Database(ctx)
	if err != nil {
		log.Fatal(err)
	}
	defer db.Close()
	applied, err := migrate.Up(ctx, db)
	if err != nil {
		log.Fatal(err)
	}
	log.Printf("Migrations complete (%d applied, schema version %d)", applied, migrate.LatestVersion)
}
