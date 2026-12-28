package profile

import (
	"context"
	"time"
)

// Store keeps only encrypted profile data and hashed session tokens.
type Store interface {
	Create(context.Context, Record) error
	ByEmail(context.Context, string) (Record, error)
	ByID(context.Context, string) (Record, error)
	Session(context.Context, []byte, string, time.Time) error
	SessionUser(context.Context, []byte, time.Time) (Record, error)
	DeleteSession(context.Context, []byte) error
	List(context.Context, int, int) ([]Record, error)
	Update(context.Context, string, int64, []byte, string, string) (Record, error)
	Audit(context.Context, string, string, string) error
	// SetBlocked changes the flag, ends the account's sessions when blocking and records the action atomically.
	SetBlocked(ctx context.Context, id string, blocked bool, actor string) (Record, error)
	AuditLog(ctx context.Context, limit, offset int) ([]AuditEntry, error)
}
