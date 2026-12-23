package sync

import (
	"bytes"
	"errors"
	"testing"
)

func TestCursorCodecOwnerBindingAndTampering(t *testing.T) {
	codec, err := NewCursorCodec(bytes.Repeat([]byte{0x55}, 32))
	if err != nil {
		t.Fatal(err)
	}
	if seq, err := codec.Decode("user-a", ""); err != nil || seq != 0 {
		t.Fatalf("empty cursor must decode to 0: seq=%d err=%v", seq, err)
	}

	tok := codec.Encode("user-a", 42)
	seq, err := codec.Decode("user-a", tok)
	if err != nil || seq != 42 {
		t.Fatalf("decode failed: seq=%d err=%v", seq, err)
	}

	// Cross-account cursor reuse MUST fail.
	if _, err := codec.Decode("user-b", tok); !errors.Is(err, ErrCursorInvalid) {
		t.Fatalf("expected ErrCursorInvalid for wrong owner, got %v", err)
	}

	// Tampered cursor MUST fail.
	bad := []byte(tok)
	bad[len(bad)-2] ^= 1
	if _, err := codec.Decode("user-a", string(bad)); !errors.Is(err, ErrCursorInvalid) {
		t.Fatalf("expected ErrCursorInvalid for tampered cursor, got %v", err)
	}

	if _, err := codec.Decode("user-a", "not-base64!!!"); !errors.Is(err, ErrCursorInvalid) {
		t.Fatalf("expected ErrCursorInvalid for garbage cursor, got %v", err)
	}
}
