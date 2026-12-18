package config

import (
	"context"
	"encoding/base64"
	"fmt"
	"os"

	"github.com/Alisher077s/dariq-android/backend/internal/profile"
	"github.com/jackc/pgx/v5/pgxpool"
)

func Database(ctx context.Context) (*pgxpool.Pool, error) {
	url := os.Getenv("DATABASE_URL")
	if url == "" {
		return nil, fmt.Errorf("DATABASE_URL is required")
	}
	db, err := pgxpool.New(ctx, url)
	if err != nil {
		return nil, fmt.Errorf("invalid database configuration")
	}
	if err = db.Ping(ctx); err != nil {
		db.Close()
		return nil, fmt.Errorf("database connection failed")
	}
	return db, nil
}
func Vault() (*profile.Vault, error) {
	key, err := base64.StdEncoding.DecodeString(os.Getenv("DARIQ_PROFILE_KEY"))
	if err != nil {
		return nil, fmt.Errorf("invalid DARIQ_PROFILE_KEY")
	}
	return profile.NewVault(key)
}
