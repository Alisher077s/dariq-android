package profile

import (
	"context"
	"errors"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
	"github.com/jackc/pgx/v5/pgxpool"
)

type Postgres struct{ DB *pgxpool.Pool }

const columns = "id,email,role,password_hash,profile_cipher,version,blocked"

type scanner interface{ Scan(...any) error }

func scan(row scanner) (Record, error) {
	var r Record
	err := row.Scan(&r.ID, &r.Email, &r.Role, &r.PasswordHash, &r.Ciphertext, &r.Version, &r.Blocked)
	if errors.Is(err, pgx.ErrNoRows) {
		return r, ErrNotFound
	}
	return r, err
}
func (p *Postgres) Create(ctx context.Context, r Record) error {
	_, err := p.DB.Exec(ctx, "INSERT INTO users(id,email,role,password_hash,profile_cipher) VALUES($1,$2,$3,$4,$5)",
		r.ID, r.Email, r.Role, r.PasswordHash, r.Ciphertext)
	var pg *pgconn.PgError
	if errors.As(err, &pg) && pg.Code == "23505" {
		return ErrConflict
	}
	return err
}
func (p *Postgres) ByEmail(ctx context.Context, email string) (Record, error) {
	return scan(p.DB.QueryRow(ctx, "SELECT "+columns+" FROM users WHERE email=$1", email))
}
func (p *Postgres) ByID(ctx context.Context, id string) (Record, error) {
	return scan(p.DB.QueryRow(ctx, "SELECT "+columns+" FROM users WHERE id=$1", id))
}
func (p *Postgres) Session(ctx context.Context, hash []byte, id string, expiry time.Time) error {
	_, err := p.DB.Exec(ctx, "INSERT INTO sessions(token_hash,user_id,expires_at) VALUES($1,$2,$3)", hash, id, expiry)
	return err
}
func (p *Postgres) SessionUser(ctx context.Context, hash []byte, now time.Time) (Record, error) {
	return scan(p.DB.QueryRow(ctx, "SELECT u.id,u.email,u.role,u.password_hash,u.profile_cipher,u.version,u.blocked FROM users u JOIN sessions s ON s.user_id=u.id WHERE s.token_hash=$1 AND s.expires_at>$2 AND NOT u.blocked", hash, now))
}
func (p *Postgres) DeleteSession(ctx context.Context, hash []byte) error {
	_, err := p.DB.Exec(ctx, "DELETE FROM sessions WHERE token_hash=$1", hash)
	return err
}
func (p *Postgres) List(ctx context.Context, limit, offset int) ([]Record, error) {
	rows, err := p.DB.Query(ctx, "SELECT "+columns+" FROM users ORDER BY created_at,id LIMIT $1 OFFSET $2", limit, offset)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []Record{}
	for rows.Next() {
		r, err := scan(rows)
		if err != nil {
			return nil, err
		}
		result = append(result, r)
	}
	return result, rows.Err()
}
func (p *Postgres) Update(ctx context.Context, id string, version int64, cipher []byte, actor, action string) (Record, error) {
	tx, err := p.DB.Begin(ctx)
	if err != nil {
		return Record{}, err
	}
	defer tx.Rollback(ctx)
	r, err := scan(tx.QueryRow(ctx, "UPDATE users SET profile_cipher=$1,version=version+1,updated_at=now() WHERE id=$2 AND version=$3 RETURNING "+columns, cipher, id, version))
	if errors.Is(err, ErrNotFound) {
		return r, ErrConflict
	}
	if err != nil {
		return r, err
	}
	if _, err = tx.Exec(ctx, "INSERT INTO audit_events(actor_id,subject_id,action) VALUES($1,$2,$3)", actor, id, action); err != nil {
		return r, err
	}
	return r, tx.Commit(ctx)
}
func (p *Postgres) Audit(ctx context.Context, actor, subject, action string) error {
	_, err := p.DB.Exec(ctx, "INSERT INTO audit_events(actor_id,subject_id,action) VALUES($1,$2,$3)", actor, subject, action)
	return err
}

// PurgeExpiredSessions removes tokens that can no longer authenticate.
func (p *Postgres) PurgeExpiredSessions(ctx context.Context) error {
	_, err := p.DB.Exec(ctx, "DELETE FROM sessions WHERE expires_at <= now()")
	return err
}

func (p *Postgres) SetBlocked(ctx context.Context, id string, blocked bool, actor string) (Record, error) {
	tx, err := p.DB.Begin(ctx)
	if err != nil {
		return Record{}, err
	}
	defer tx.Rollback(ctx)
	r, err := scan(tx.QueryRow(ctx, "UPDATE users SET blocked=$1,updated_at=now() WHERE id=$2 RETURNING "+columns, blocked, id))
	if err != nil {
		return r, err
	}
	action := "user.unblock.admin"
	if blocked {
		action = "user.block.admin"
		if _, err = tx.Exec(ctx, "DELETE FROM sessions WHERE user_id=$1", id); err != nil {
			return r, err
		}
	}
	if _, err = tx.Exec(ctx, "INSERT INTO audit_events(actor_id,subject_id,action) VALUES($1,$2,$3)", actor, id, action); err != nil {
		return r, err
	}
	return r, tx.Commit(ctx)
}

// AuditLog returns the newest entries first.
func (p *Postgres) AuditLog(ctx context.Context, limit, offset int) ([]AuditEntry, error) {
	rows, err := p.DB.Query(ctx, `SELECT a.id,a.action,a.actor_id,actor.email,a.subject_id,subject.email,a.created_at
		FROM audit_events a JOIN users actor ON actor.id=a.actor_id JOIN users subject ON subject.id=a.subject_id
		ORDER BY a.id DESC LIMIT $1 OFFSET $2`, limit, offset)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []AuditEntry{}
	for rows.Next() {
		var e AuditEntry
		if err := rows.Scan(&e.ID, &e.Action, &e.ActorID, &e.ActorEmail, &e.SubjectID, &e.SubjectEmail, &e.CreatedAt); err != nil {
			return nil, err
		}
		result = append(result, e)
	}
	return result, rows.Err()
}
