package main

import (
	"context"
	"log"
	"os"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/config"
	"github.com/Alisher077s/dariq-android/backend/internal/profile"
)

func main() {
	email, err := profile.Email(os.Getenv("DARIQ_ADMIN_EMAIL"))
	if err != nil {
		log.Fatal("valid DARIQ_ADMIN_EMAIL required")
	}
	password := os.Getenv("DARIQ_ADMIN_PASSWORD")
	if len(password) < 12 || len(password) > 128 {
		log.Fatal("DARIQ_ADMIN_PASSWORD must be 12–128 bytes")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	db, err := config.Database(ctx)
	if err != nil {
		log.Fatal(err)
	}
	defer db.Close()
	vault, err := config.Vault()
	if err != nil {
		log.Fatal(err)
	}
	id, err := profile.NewID()
	if err != nil {
		log.Fatal(err)
	}
	hash, err := profile.HashPassword(password)
	if err != nil {
		log.Fatal(err)
	}
	data, err := vault.Seal(id, profile.Profile{FirstName: "DariQ", LastName: "Admin"})
	if err != nil {
		log.Fatal(err)
	}
	store := &profile.Postgres{DB: db}
	if err = store.Create(ctx, profile.Record{ID: id, Email: email, Role: "admin", PasswordHash: hash, Ciphertext: data}); err != nil {
		log.Fatal("admin not created; existing accounts are never promoted: ", err)
	}
	log.Print("Admin created")
}
