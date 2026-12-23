package sync

import (
	"crypto/sha256"
	"encoding/binary"
	"encoding/json"
	"errors"
	"time"
)

const (
	MaxBatchOperations  = 50
	MaxBatchBytes       = 256 << 10
	DefaultChangesLimit = 100
	MaxChangesLimit     = 200
)

const (
	EntityMedicine = "medicine"
	EntityFavorite = "favorite"
	EntitySchedule = "schedule"
	EntityDoseLog  = "doseLog"
)

const (
	StatusApplied  = "applied"
	StatusConflict = "conflict"
	StatusRejected = "rejected"
)

var (
	ErrInvalid         = errors.New("invalid sync request")
	ErrConsentRequired = errors.New("cloud sync consent required")
	ErrCursorInvalid   = errors.New("invalid sync cursor")
	ErrCursorExpired   = errors.New("sync cursor expired")
	ErrNotFound        = errors.New("not found")
	ErrConflict        = errors.New("conflict")
)

// ValidEntityType reports whether t is a supported sync entity type.
func ValidEntityType(t string) bool {
	switch t {
	case EntityMedicine, EntityFavorite, EntitySchedule, EntityDoseLog:
		return true
	default:
		return false
	}
}

// Operation represents a single client mutation sent to POST /api/v1/sync.
// Owner is NEVER accepted from the request body; it always comes from the session.
type Operation struct {
	OperationID string          `json:"operationId"`
	EntityType  string          `json:"entityType"`
	EntityID    string          `json:"entityId"`
	BaseVersion int64           `json:"baseVersion"`
	Deleted     bool            `json:"deleted"`
	Payload     json.RawMessage `json:"payload,omitempty"`
}

// Request is the POST /api/v1/sync request body.
type Request struct {
	Operations []Operation `json:"operations"`
}

// OperationResult describes the per-operation outcome of POST /api/v1/sync.
// Replaying an identical operationId returns the original result.
type OperationResult struct {
	OperationID   string          `json:"operationId"`
	EntityType    string          `json:"entityType"`
	EntityID      string          `json:"entityId"`
	Status        string          `json:"status"`
	Version       int64           `json:"version,omitempty"`
	Deleted       bool            `json:"deleted,omitempty"`
	Seq           int64           `json:"seq,omitempty"`
	Code          string          `json:"code,omitempty"`
	Error         string          `json:"error,omitempty"`
	ServerVersion int64           `json:"serverVersion,omitempty"`
	ServerDeleted bool            `json:"serverDeleted,omitempty"`
	ServerPayload json.RawMessage `json:"serverPayload,omitempty"`
	Replayed      bool            `json:"replayed,omitempty"`
}

// Response is returned by POST /api/v1/sync.
type Response struct {
	Results []OperationResult `json:"results"`
}

// ChangeEvent represents a committed mutation or tombstone in GET /api/v1/sync/changes.
type ChangeEvent struct {
	Seq        int64           `json:"seq"`
	EntityType string          `json:"entityType"`
	EntityID   string          `json:"entityId"`
	Version    int64           `json:"version"`
	Deleted    bool            `json:"deleted"`
	Payload    json.RawMessage `json:"payload,omitempty"`
	ChangedAt  time.Time       `json:"changedAt"`
}

// ChangesResponse is returned by GET /api/v1/sync/changes.
type ChangesResponse struct {
	Changes    []ChangeEvent `json:"changes"`
	NextCursor string        `json:"nextCursor"`
	HasMore    bool          `json:"hasMore"`
}

// ConsentState describes a user's explicit cloud sync consent status.
type ConsentState struct {
	Enabled        bool       `json:"enabled"`
	ConsentVersion int64      `json:"version"`
	UpdatedAt      *time.Time `json:"updatedAt,omitempty"`
}

// ConsentUpdate updates a user's explicit cloud sync consent.
type ConsentUpdate struct {
	Enabled         bool `json:"enabled"`
	DeleteCloudData bool `json:"deleteCloudData,omitempty"`
}

// hashOperation computes a canonical SHA-256 digest of an operation to detect
// mismatched replays sharing the same operationId.
func hashOperation(op Operation) []byte {
	h := sha256.New()
	writePart := func(s string) {
		var b [4]byte
		binary.BigEndian.PutUint32(b[:], uint32(len(s)))
		h.Write(b[:])
		h.Write([]byte(s))
	}
	writePart(op.EntityType)
	writePart(op.EntityID)
	var vb [8]byte
	binary.BigEndian.PutUint64(vb[:], uint64(op.BaseVersion))
	h.Write(vb[:])
	if op.Deleted {
		h.Write([]byte{1})
	} else {
		h.Write([]byte{0})
	}
	canonicalPayload := canonicalizeJSON(op.Payload)
	h.Write(canonicalPayload)
	return h.Sum(nil)
}

func canonicalizeJSON(raw json.RawMessage) []byte {
	if len(raw) == 0 {
		return nil
	}
	var v any
	if err := json.Unmarshal(raw, &v); err != nil {
		return raw
	}
	out, err := json.Marshal(v)
	if err != nil {
		return raw
	}
	return out
}
