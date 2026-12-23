package crypto

import (
	"bytes"
	"errors"
	"testing"
)

func TestEnvelopeCipherRoundTripAndBinding(t *testing.T) {
	key := bytes.Repeat([]byte{0x42}, 32)
	c, err := NewEnvelopeCipher(key)
	if err != nil {
		t.Fatal(err)
	}
	plain := []byte(`{"dosageText":"Test 10 mg"}`)
	sealed, err := c.Seal("user-a", "schedule", "11111111-1111-1111-1111-111111111111", plain)
	if err != nil {
		t.Fatal(err)
	}
	if sealed[0] != Version1 {
		t.Fatalf("expected version %d, got %d", Version1, sealed[0])
	}
	if bytes.Contains(sealed, []byte("Test 10 mg")) {
		t.Fatal("plaintext dosage leaked into ciphertext")
	}

	got, err := c.Open("user-a", "schedule", "11111111-1111-1111-1111-111111111111", sealed)
	if err != nil || !bytes.Equal(got, plain) {
		t.Fatalf("open failed: got=%q err=%v", got, err)
	}

	// Swapping user, entityType, or entityID must fail.
	if _, err := c.Open("user-b", "schedule", "11111111-1111-1111-1111-111111111111", sealed); err == nil {
		t.Fatal("expected user swap to fail")
	}
	if _, err := c.Open("user-a", "medicine", "11111111-1111-1111-1111-111111111111", sealed); err == nil {
		t.Fatal("expected entityType swap to fail")
	}
	if _, err := c.Open("user-a", "schedule", "22222222-2222-2222-2222-222222222222", sealed); err == nil {
		t.Fatal("expected entityID swap to fail")
	}

	// Tampered byte must fail.
	tampered := append([]byte(nil), sealed...)
	tampered[len(tampered)-1] ^= 0xFF
	if _, err := c.Open("user-a", "schedule", "11111111-1111-1111-1111-111111111111", tampered); err == nil {
		t.Fatal("expected tampering to fail")
	}

	// Ambiguity check: ("ab", "c", "d") vs ("a", "bc", "d") must differ.
	if _, err := c.Open("ab", "c", "d", sealed); err == nil {
		t.Fatal("expected mismatched binding to fail")
	}
	s2, err := c.Seal("a", "bc", "d", plain)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := c.Open("ab", "c", "d", s2); err == nil {
		t.Fatal("length-prefixed AAD must prevent boundary collision")
	}
}

func TestEnvelopeCipherVersionsAndLegacy(t *testing.T) {
	key := bytes.Repeat([]byte{0x11}, 32)
	c, err := NewEnvelopeCipher(key)
	if err != nil {
		t.Fatal(err)
	}
	plain := []byte(`{"name":"Legacy Example"}`)

	legacy, err := c.SealLegacyV0("user-1", plain)
	if err != nil {
		t.Fatal(err)
	}
	// Make sure first byte isn't accidentally Version1 for this assertion.
	for legacy[0] == Version1 {
		legacy, err = c.SealLegacyV0("user-1", plain)
		if err != nil {
			t.Fatal(err)
		}
	}

	if _, err := c.Open("user-1", "medicine", "id-1", legacy); !errors.Is(err, ErrUnknownVersion) {
		t.Fatalf("expected ErrUnknownVersion in strict Open, got %v", err)
	}
	if _, err := c.OpenCompatible("user-1", "medicine", "id-1", legacy, false); !errors.Is(err, ErrUnknownVersion) {
		t.Fatalf("expected ErrUnknownVersion when legacy disabled, got %v", err)
	}
	got, err := c.OpenCompatible("user-1", "medicine", "id-1", legacy, true)
	if err != nil || !bytes.Equal(got, plain) {
		t.Fatalf("expected legacy open to succeed: got=%q err=%v", got, err)
	}
	if _, err := c.OpenCompatible("user-2", "medicine", "id-1", legacy, true); err == nil {
		t.Fatal("expected legacy user swap to fail")
	}
}

func TestDeriveSubkey(t *testing.T) {
	master := bytes.Repeat([]byte{0x09}, 32)
	k1, err := DeriveSubkey(master, "sync-v1")
	if err != nil {
		t.Fatal(err)
	}
	k2, err := DeriveSubkey(master, "cursor-v1")
	if err != nil {
		t.Fatal(err)
	}
	if len(k1) != 32 || bytes.Equal(k1, k2) || bytes.Equal(k1, master) {
		t.Fatal("derived subkeys must be distinct 32-byte keys")
	}
	if _, err := DeriveSubkey([]byte("short"), "x"); !errors.Is(err, ErrInvalidKey) {
		t.Fatalf("expected ErrInvalidKey, got %v", err)
	}
}
