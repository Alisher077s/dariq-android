package config

import (
	"bytes"
	"encoding/base64"
	"testing"
)

func TestSyncAndCursorKeyDerivation(t *testing.T) {
	profileKey := bytes.Repeat([]byte{0x22}, 32)
	t.Setenv("DARIQ_PROFILE_KEY", base64.StdEncoding.EncodeToString(profileKey))
	t.Setenv("DARIQ_SYNC_KEY", "")
	t.Setenv("DARIQ_CURSOR_KEY", "")

	c, err := SyncCipher()
	if err != nil {
		t.Fatalf("derived sync cipher: %v", err)
	}
	ck, err := CursorKey()
	if err != nil {
		t.Fatalf("derived cursor key: %v", err)
	}
	if len(ck) != 32 || bytes.Equal(ck, profileKey) {
		t.Fatal("cursor key must be derived and distinct from profile key")
	}
	ct, err := c.Seal("u1", "schedule", "s1", []byte("synthetic"))
	if err != nil {
		t.Fatal(err)
	}
	if pt, err := c.Open("u1", "schedule", "s1", ct); err != nil || string(pt) != "synthetic" {
		t.Fatalf("roundtrip failed: %q %v", pt, err)
	}

	// Explicit DARIQ_SYNC_KEY overrides derivation.
	syncOverride := bytes.Repeat([]byte{0x33}, 32)
	t.Setenv("DARIQ_SYNC_KEY", base64.StdEncoding.EncodeToString(syncOverride))
	if _, err := SyncCipher(); err != nil {
		t.Fatalf("explicit sync key: %v", err)
	}
	t.Setenv("DARIQ_SYNC_KEY", "bad-base64!")
	if _, err := SyncCipher(); err == nil {
		t.Fatal("invalid DARIQ_SYNC_KEY must fail")
	}
}
