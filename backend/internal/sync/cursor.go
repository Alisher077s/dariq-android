package sync

import (
	"crypto/hmac"
	"crypto/sha256"
	"encoding/base64"
	"encoding/binary"
	"errors"
)

const cursorVersion byte = 1

// CursorCodec produces opaque HMAC-authenticated sync cursors bound to a specific userID.
type CursorCodec struct {
	key []byte
}

// NewCursorCodec constructs a cursor codec using a 32-byte secret key.
func NewCursorCodec(key []byte) (*CursorCodec, error) {
	if len(key) != 32 {
		return nil, errors.New("cursor key must contain 32 bytes")
	}
	cp := make([]byte, 32)
	copy(cp, key)
	return &CursorCodec{key: cp}, nil
}

// Encode serializes (userID, seq) as an opaque base64url token.
func (c *CursorCodec) Encode(userID string, seq int64) string {
	var body [9]byte
	body[0] = cursorVersion
	binary.BigEndian.PutUint64(body[1:], uint64(seq))
	mac := c.sign(userID, body[:])
	out := make([]byte, 0, len(body)+len(mac))
	out = append(out, body[:]...)
	out = append(out, mac...)
	return base64.RawURLEncoding.EncodeToString(out)
}

// Decode verifies the token signature against userID and returns the sequence number.
// An empty token represents the start of the stream (seq = 0).
func (c *CursorCodec) Decode(userID, token string) (int64, error) {
	if token == "" {
		return 0, nil
	}
	raw, err := base64.RawURLEncoding.DecodeString(token)
	if err != nil || len(raw) != 9+sha256.Size {
		return 0, ErrCursorInvalid
	}
	if raw[0] != cursorVersion {
		return 0, ErrCursorInvalid
	}
	body := raw[:9]
	expected := c.sign(userID, body)
	if !hmac.Equal(raw[9:], expected) {
		return 0, ErrCursorInvalid
	}
	seq := int64(binary.BigEndian.Uint64(body[1:]))
	if seq < 0 {
		return 0, ErrCursorInvalid
	}
	return seq, nil
}

func (c *CursorCodec) sign(userID string, body []byte) []byte {
	m := hmac.New(sha256.New, c.key)
	m.Write([]byte(userID))
	m.Write([]byte{0})
	m.Write(body)
	return m.Sum(nil)
}
