package crypto

import (
	"crypto/aes"
	"crypto/cipher"
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"encoding/binary"
	"errors"
	"fmt"
)

const (
	// Version1 is the current AES-256-GCM envelope format: [0x01][12-byte nonce][ciphertext+tag].
	Version1 byte = 1
)

var (
	ErrInvalidKey     = errors.New("encryption key must contain 32 bytes")
	ErrCiphertextBad  = errors.New("invalid or corrupted ciphertext")
	ErrUnknownVersion = errors.New("unsupported ciphertext format version")
)

// EnvelopeCipher encrypts sensitive medical payloads bound to (userID, entityType, entityID).
type EnvelopeCipher struct {
	aead cipher.AEAD
}

// NewEnvelopeCipher creates an AES-256-GCM cipher from a 32-byte key.
func NewEnvelopeCipher(key []byte) (*EnvelopeCipher, error) {
	if len(key) != 32 {
		return nil, ErrInvalidKey
	}
	block, err := aes.NewCipher(key)
	if err != nil {
		return nil, err
	}
	aead, err := cipher.NewGCM(block)
	if err != nil {
		return nil, err
	}
	return &EnvelopeCipher{aead: aead}, nil
}

// DeriveSubkey derives a 32-byte domain-separated subkey from a 32-byte master key.
func DeriveSubkey(master []byte, purpose string) ([]byte, error) {
	if len(master) != 32 {
		return nil, ErrInvalidKey
	}
	if purpose == "" {
		return nil, errors.New("purpose must not be empty")
	}
	mac := hmac.New(sha256.New, master)
	mac.Write([]byte("dariq-hkdf-v1\x00"))
	mac.Write([]byte(purpose))
	return mac.Sum(nil), nil
}

// aad builds unambiguous length-prefixed associated data binding ciphertext to owner and record.
func aad(userID, entityType, entityID string) []byte {
	total := 4 + len(userID) + 4 + len(entityType) + 4 + len(entityID)
	out := make([]byte, 0, total)
	appendPart := func(s string) {
		var lenBuf [4]byte
		binary.BigEndian.PutUint32(lenBuf[:], uint32(len(s)))
		out = append(out, lenBuf[:]...)
		out = append(out, s...)
	}
	appendPart(userID)
	appendPart(entityType)
	appendPart(entityID)
	return out
}

// Seal encrypts plaintext using Version1 envelope format and owner/record AAD.
func (c *EnvelopeCipher) Seal(userID, entityType, entityID string, plaintext []byte) ([]byte, error) {
	nonce := make([]byte, c.aead.NonceSize())
	if _, err := rand.Read(nonce); err != nil {
		return nil, fmt.Errorf("generate nonce: %w", err)
	}
	out := make([]byte, 1, 1+len(nonce)+len(plaintext)+c.aead.Overhead())
	out[0] = Version1
	out = append(out, nonce...)
	out = c.aead.Seal(out, nonce, plaintext, aad(userID, entityType, entityID))
	return out, nil
}

// Open decrypts a Version1 envelope and verifies owner/record AAD binding.
func (c *EnvelopeCipher) Open(userID, entityType, entityID string, data []byte) ([]byte, error) {
	n := c.aead.NonceSize()
	if len(data) < 1+n+c.aead.Overhead() {
		return nil, ErrCiphertextBad
	}
	if data[0] != Version1 {
		return nil, ErrUnknownVersion
	}
	nonce := data[1 : 1+n]
	ct := data[1+n:]
	plain, err := c.aead.Open(nil, nonce, ct, aad(userID, entityType, entityID))
	if err != nil {
		return nil, ErrCiphertextBad
	}
	return plain, nil
}

// OpenCompatible reads Version1 envelopes and falls back to legacy unversioned format
// (raw [nonce][ciphertext+tag] with userID as AAD) when legacyFallback is enabled.
// Used to preserve backward compatibility with older encrypted formats during migrations.
func (c *EnvelopeCipher) OpenCompatible(userID, entityType, entityID string, data []byte, allowLegacy bool) ([]byte, error) {
	if len(data) == 0 {
		return nil, ErrCiphertextBad
	}
	if data[0] == Version1 {
		return c.Open(userID, entityType, entityID, data)
	}
	if !allowLegacy {
		return nil, ErrUnknownVersion
	}
	n := c.aead.NonceSize()
	if len(data) < n+c.aead.Overhead() {
		return nil, ErrCiphertextBad
	}
	plain, err := c.aead.Open(nil, data[:n], data[n:], []byte(userID))
	if err != nil {
		return nil, ErrCiphertextBad
	}
	return plain, nil
}

// SealLegacyV0 exists for migration/compatibility tests simulating the pre-versioned format.
func (c *EnvelopeCipher) SealLegacyV0(userID string, plaintext []byte) ([]byte, error) {
	nonce := make([]byte, c.aead.NonceSize())
	if _, err := rand.Read(nonce); err != nil {
		return nil, err
	}
	return c.aead.Seal(nonce, nonce, plaintext, []byte(userID)), nil
}
