package profile

import (
	"crypto/aes"
	"crypto/cipher"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"encoding/hex"
	"encoding/json"
	"fmt"

	"golang.org/x/crypto/argon2"
)

type Vault struct{ aead cipher.AEAD }

func NewVault(key []byte) (*Vault, error) {
	if len(key) != 32 {
		return nil, fmt.Errorf("encryption key must contain 32 bytes")
	}
	block, err := aes.NewCipher(key)
	if err != nil {
		return nil, err
	}
	aead, err := cipher.NewGCM(block)
	if err != nil {
		return nil, err
	}
	return &Vault{aead: aead}, nil
}

func Random(n int) ([]byte, error) {
	b := make([]byte, n)
	_, err := rand.Read(b)
	return b, err
}
func NewID() (string, error) {
	b, err := Random(16)
	return hex.EncodeToString(b), err
}
func (v *Vault) Seal(id string, p Profile) ([]byte, error) {
	data, err := json.Marshal(p)
	if err != nil {
		return nil, err
	}
	nonce, err := Random(v.aead.NonceSize())
	if err != nil {
		return nil, err
	}
	return v.aead.Seal(nonce, nonce, data, []byte(id)), nil
}
func (v *Vault) Open(id string, data []byte) (Profile, error) {
	var p Profile
	n := v.aead.NonceSize()
	if len(data) < n {
		return p, ErrInvalid
	}
	plain, err := v.aead.Open(nil, data[:n], data[n:], []byte(id))
	if err != nil {
		return p, err
	}
	err = json.Unmarshal(plain, &p)
	return p, err
}

// Version 1: Argon2id, 64 MiB, 3 passes, 2 lanes, 16-byte salt.
func HashPassword(password string) ([]byte, error) {
	salt, err := Random(16)
	if err != nil {
		return nil, err
	}
	hash := argon2.IDKey([]byte(password), salt, 3, 64*1024, 2, 32)
	return append(append([]byte{1}, salt...), hash...), nil
}
func CheckPassword(password string, encoded []byte) bool {
	if len(encoded) != 49 || encoded[0] != 1 {
		return false
	}
	hash := argon2.IDKey([]byte(password), encoded[1:17], 3, 64*1024, 2, 32)
	return subtle.ConstantTimeCompare(hash, encoded[17:]) == 1
}
func TokenHash(token string) []byte {
	hash := sha256.Sum256([]byte(token))
	return hash[:]
}
