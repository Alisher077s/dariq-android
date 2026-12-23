package config

import (
	"context"
	"encoding/base64"
	"fmt"
	"os"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/crypto"
	"github.com/Alisher077s/dariq-android/backend/internal/profile"
	"github.com/jackc/pgx/v5/pgxpool"
)

func Database(ctx context.Context) (*pgxpool.Pool, error) {
	url := os.Getenv("DATABASE_URL")
	if url == "" {
		return nil, fmt.Errorf("DATABASE_URL is required")
	}
	cfg, err := pgxpool.ParseConfig(url)
	if err != nil {
		return nil, fmt.Errorf("invalid database configuration")
	}
	cfg.MaxConns = 16
	cfg.MinConns = 1
	cfg.MaxConnLifetime = 30 * time.Minute
	cfg.MaxConnIdleTime = 5 * time.Minute
	cfg.HealthCheckPeriod = 30 * time.Second
	cfg.ConnConfig.ConnectTimeout = 5 * time.Second

	db, err := pgxpool.NewWithConfig(ctx, cfg)
	if err != nil {
		return nil, fmt.Errorf("invalid database configuration")
	}
	if err = db.Ping(ctx); err != nil {
		db.Close()
		return nil, fmt.Errorf("database connection failed")
	}
	return db, nil
}

func decodeKey(envName string) ([]byte, error) {
	raw := os.Getenv(envName)
	if raw == "" {
		return nil, fmt.Errorf("%s is required", envName)
	}
	key, err := base64.StdEncoding.DecodeString(raw)
	if err != nil || len(key) != 32 {
		return nil, fmt.Errorf("invalid %s", envName)
	}
	return key, nil
}

func Vault() (*profile.Vault, error) {
	key, err := decodeKey("DARIQ_PROFILE_KEY")
	if err != nil {
		return nil, err
	}
	return profile.NewVault(key)
}

// SyncCipher returns the AES-256-GCM cipher for cloud sync payloads.
// Uses DARIQ_SYNC_KEY if set, otherwise derives a domain-separated subkey from DARIQ_PROFILE_KEY.
func SyncCipher() (*crypto.EnvelopeCipher, error) {
	key, err := syncKey()
	if err != nil {
		return nil, err
	}
	return crypto.NewEnvelopeCipher(key)
}

// CursorKey returns the HMAC key binding sync cursors to their owner.
// Uses DARIQ_CURSOR_KEY if set, otherwise derives a distinct subkey from the sync key.
func CursorKey() ([]byte, error) {
	if os.Getenv("DARIQ_CURSOR_KEY") != "" {
		return decodeKey("DARIQ_CURSOR_KEY")
	}
	base, err := syncKey()
	if err != nil {
		return nil, err
	}
	return crypto.DeriveSubkey(base, "sync-cursor-v1")
}

func syncKey() ([]byte, error) {
	if os.Getenv("DARIQ_SYNC_KEY") != "" {
		return decodeKey("DARIQ_SYNC_KEY")
	}
	profileKey, err := decodeKey("DARIQ_PROFILE_KEY")
	if err != nil {
		return nil, err
	}
	return crypto.DeriveSubkey(profileKey, "sync-payload-v1")
}
