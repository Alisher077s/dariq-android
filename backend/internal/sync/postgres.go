package sync

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"io"
	"strconv"
	"time"

	"github.com/Alisher077s/dariq-android/backend/internal/crypto"
	"github.com/Alisher077s/dariq-android/backend/internal/doselog"
	"github.com/Alisher077s/dariq-android/backend/internal/favorite"
	"github.com/Alisher077s/dariq-android/backend/internal/httputil"
	"github.com/Alisher077s/dariq-android/backend/internal/medicine"
	"github.com/Alisher077s/dariq-android/backend/internal/schedule"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
	"github.com/jackc/pgx/v5/pgxpool"
)

// Postgres implements sync.Store as well as medicine, favorite, schedule, and doselog services.
type Postgres struct {
	DB     *pgxpool.Pool
	Cipher *crypto.EnvelopeCipher
	Cursor *CursorCodec
}

type syncStateRow struct {
	enabled         bool
	nextSeq         int64
	minAvailableSeq int64
	consentVersion  int64
	consentUpdated  *time.Time
}

func (p *Postgres) ensureAndLockState(ctx context.Context, tx pgx.Tx, userID string) (syncStateRow, error) {
	if _, err := tx.Exec(ctx, "INSERT INTO user_sync_state(user_id) VALUES($1) ON CONFLICT (user_id) DO NOTHING", userID); err != nil {
		return syncStateRow{}, err
	}
	var st syncStateRow
	err := tx.QueryRow(ctx, `
		SELECT sync_enabled, next_seq, min_available_seq, consent_version, consent_updated_at
		FROM user_sync_state
		WHERE user_id=$1
		FOR UPDATE
	`, userID).Scan(&st.enabled, &st.nextSeq, &st.minAvailableSeq, &st.consentVersion, &st.consentUpdated)
	return st, err
}

func (p *Postgres) appendChange(ctx context.Context, tx pgx.Tx, userID string, st *syncStateRow, entityType, entityID string, version int64, deleted bool, plaintext []byte) (int64, error) {
	st.nextSeq++
	var cipherBytes []byte
	if !deleted {
		var err error
		cipherBytes, err = p.Cipher.Seal(userID, entityType, entityID, plaintext)
		if err != nil {
			return 0, err
		}
	}
	if _, err := tx.Exec(ctx, `
		UPDATE user_sync_state SET next_seq=$2, updated_at=now() WHERE user_id=$1
	`, userID, st.nextSeq); err != nil {
		return 0, err
	}
	if _, err := tx.Exec(ctx, `
		INSERT INTO sync_changes(user_id, seq, entity_type, entity_id, version, deleted, payload_cipher)
		VALUES($1, $2, $3, $4::uuid, $5, $6, $7)
	`, userID, st.nextSeq, entityType, entityID, version, deleted, cipherBytes); err != nil {
		return 0, err
	}
	return st.nextSeq, nil
}

func (p *Postgres) wipeUserSyncData(ctx context.Context, tx pgx.Tx, userID string) error {
	stmts := []string{
		"DELETE FROM dose_logs WHERE user_id=$1",
		"DELETE FROM schedules WHERE user_id=$1",
		"DELETE FROM favorites WHERE user_id=$1",
		"DELETE FROM personal_medicines WHERE user_id=$1",
		"DELETE FROM sync_operations WHERE user_id=$1",
		"DELETE FROM sync_changes WHERE user_id=$1",
	}
	for _, sql := range stmts {
		if _, err := tx.Exec(ctx, sql, userID); err != nil {
			return err
		}
	}
	_, err := tx.Exec(ctx, `
		UPDATE user_sync_state
		SET stream_generation=stream_generation+1, min_available_seq=0, updated_at=now()
		WHERE user_id=$1
	`, userID)
	return err
}

func (p *Postgres) GetConsent(ctx context.Context, userID string) (ConsentState, error) {
	var st ConsentState
	err := p.DB.QueryRow(ctx, `
		SELECT sync_enabled, consent_version, consent_updated_at
		FROM user_sync_state
		WHERE user_id=$1
	`, userID).Scan(&st.Enabled, &st.ConsentVersion, &st.UpdatedAt)
	if errors.Is(err, pgx.ErrNoRows) {
		return ConsentState{Enabled: false, ConsentVersion: 1}, nil
	}
	return st, err
}

func (p *Postgres) SetConsent(ctx context.Context, userID string, upd ConsentUpdate) (ConsentState, error) {
	tx, err := p.DB.Begin(ctx)
	if err != nil {
		return ConsentState{}, err
	}
	defer tx.Rollback(ctx)

	st, err := p.ensureAndLockState(ctx, tx, userID)
	if err != nil {
		return ConsentState{}, err
	}
	if !upd.Enabled && upd.DeleteCloudData {
		if err := p.wipeUserSyncData(ctx, tx, userID); err != nil {
			return ConsentState{}, err
		}
	}
	var out ConsentState
	if err := tx.QueryRow(ctx, `
		UPDATE user_sync_state
		SET sync_enabled=$2,
		    consent_version=consent_version+1,
		    consent_updated_at=now(),
		    updated_at=now()
		WHERE user_id=$1
		RETURNING sync_enabled, consent_version, consent_updated_at
	`, userID, upd.Enabled).Scan(&out.Enabled, &out.ConsentVersion, &out.UpdatedAt); err != nil {
		return ConsentState{}, err
	}
	action := "sync.consent.enabled"
	if !upd.Enabled {
		if upd.DeleteCloudData {
			action = "sync.consent.revoked_deleted"
		} else {
			action = "sync.consent.revoked"
		}
	}
	_ = st
	if _, err := tx.Exec(ctx, "INSERT INTO audit_events(actor_id, subject_id, action) VALUES($1,$2,$3)", userID, userID, action); err != nil {
		return ConsentState{}, err
	}
	return out, tx.Commit(ctx)
}

func (p *Postgres) DeleteCloudData(ctx context.Context, userID string) error {
	tx, err := p.DB.Begin(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback(ctx)

	if _, err := p.ensureAndLockState(ctx, tx, userID); err != nil {
		return err
	}
	if err := p.wipeUserSyncData(ctx, tx, userID); err != nil {
		return err
	}
	if _, err := tx.Exec(ctx, "INSERT INTO audit_events(actor_id, subject_id, action) VALUES($1,$2,$3)", userID, userID, "sync.data.deleted"); err != nil {
		return err
	}
	return tx.Commit(ctx)
}

// CompactChangesBefore removes change-log events up to and including seq for userID,
// advancing min_available_seq so stale cursors receive ErrCursorExpired.
func (p *Postgres) CompactChangesBefore(ctx context.Context, userID string, seq int64) error {
	if seq < 0 {
		return ErrInvalid
	}
	tx, err := p.DB.Begin(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback(ctx)
	st, err := p.ensureAndLockState(ctx, tx, userID)
	if err != nil {
		return err
	}
	if seq > st.nextSeq {
		seq = st.nextSeq
	}
	if _, err := tx.Exec(ctx, "DELETE FROM sync_changes WHERE user_id=$1 AND seq <= $2", userID, seq); err != nil {
		return err
	}
	if _, err := tx.Exec(ctx, "UPDATE user_sync_state SET min_available_seq=GREATEST(min_available_seq,$2), updated_at=now() WHERE user_id=$1", userID, seq); err != nil {
		return err
	}
	return tx.Commit(ctx)
}

func decodeStrictRaw(raw json.RawMessage, dst any) error {
	if len(raw) == 0 {
		return ErrInvalid
	}
	dec := json.NewDecoder(bytes.NewReader(raw))
	dec.DisallowUnknownFields()
	if err := dec.Decode(dst); err != nil {
		return ErrInvalid
	}
	if err := dec.Decode(&struct{}{}); err != io.EOF {
		return ErrInvalid
	}
	return nil
}

func rejectedOp(op Operation, code, msg string) OperationResult {
	return OperationResult{
		OperationID: op.OperationID,
		EntityType:  op.EntityType,
		EntityID:    op.EntityID,
		Status:      StatusRejected,
		Code:        code,
		Error:       msg,
	}
}

func (p *Postgres) saveOperationResult(ctx context.Context, tx pgx.Tx, userID, opID string, reqHash []byte, res OperationResult) error {
	// Keep medical payloads encrypted, including the original conflict snapshot.
	var encrypted []byte
	if len(res.ServerPayload) > 0 {
		var err error
		encrypted, err = p.Cipher.Seal(userID, "syncOperation", opID, res.ServerPayload)
		if err != nil {
			return err
		}
	}
	stored := res
	stored.ServerPayload = nil
	stored.Replayed = false
	data, err := json.Marshal(stored)
	if err != nil {
		return err
	}
	_, err = tx.Exec(ctx, `
        INSERT INTO sync_operations(user_id, operation_id, request_hash, result_json, server_payload_cipher)
        VALUES($1, $2::uuid, $3, $4::jsonb, $5)
    `, userID, opID, reqHash, data, encrypted)
	return err
}

// A failed PostgreSQL statement aborts its transaction. Isolate writes that may
// violate a unique constraint in a savepoint before reporting a rejection.
func execMedicineWrite(ctx context.Context, tx pgx.Tx, sql string, args ...any) error {
	nested, err := tx.Begin(ctx)
	if err != nil {
		return err
	}
	if _, err = nested.Exec(ctx, sql, args...); err != nil {
		if rollbackErr := nested.Rollback(ctx); rollbackErr != nil {
			return rollbackErr
		}
		return err
	}
	return nested.Commit(ctx)
}

func (p *Postgres) ApplyBatch(ctx context.Context, userID string, ops []Operation) ([]OperationResult, error) {
	if len(ops) == 0 || len(ops) > MaxBatchOperations {
		return nil, ErrInvalid
	}
	// Quick pre-check of consent before looping operations.
	consent, err := p.GetConsent(ctx, userID)
	if err != nil {
		return nil, err
	}
	if !consent.Enabled {
		return nil, ErrConsentRequired
	}

	results := make([]OperationResult, 0, len(ops))
	for _, op := range ops {
		res, err := p.applySingle(ctx, userID, op)
		if err != nil {
			return nil, err
		}
		results = append(results, res)
	}
	return results, nil
}

func (p *Postgres) applySingle(ctx context.Context, userID string, op Operation) (OperationResult, error) {
	opID, err := httputil.ValidateUUID(op.OperationID)
	if err != nil {
		return rejectedOp(op, "INVALID_OPERATION_ID", "operationId must be a valid UUID"), nil
	}
	op.OperationID = opID
	if !ValidEntityType(op.EntityType) {
		return rejectedOp(op, "INVALID_ENTITY_TYPE", "unsupported entityType"), nil
	}
	entityID, err := httputil.ValidateUUID(op.EntityID)
	if err != nil {
		return rejectedOp(op, "INVALID_ENTITY_ID", "entityId must be a valid UUID"), nil
	}
	op.EntityID = entityID
	if op.BaseVersion < 0 {
		return rejectedOp(op, "INVALID_BASE_VERSION", "baseVersion must be >= 0"), nil
	}
	if op.Deleted && op.BaseVersion == 0 {
		return rejectedOp(op, "INVALID_DELETE", "delete requires baseVersion >= 1"), nil
	}

	reqHash := hashOperation(op)

	tx, err := p.DB.Begin(ctx)
	if err != nil {
		return OperationResult{}, err
	}
	defer tx.Rollback(ctx)

	st, err := p.ensureAndLockState(ctx, tx, userID)
	if err != nil {
		return OperationResult{}, err
	}
	if !st.enabled {
		return OperationResult{}, ErrConsentRequired
	}

	// Idempotency check on operationId.
	var storedHash, storedResult, storedPayload []byte
	err = tx.QueryRow(ctx, `
		SELECT request_hash, result_json, server_payload_cipher FROM sync_operations
		WHERE user_id=$1 AND operation_id=$2::uuid
	`, userID, op.OperationID).Scan(&storedHash, &storedResult, &storedPayload)
	if err == nil {
		if !bytes.Equal(storedHash, reqHash) {
			return rejectedOp(op, "OPERATION_MISMATCH", "operationId already used with different content"), nil
		}
		var prev OperationResult
		if err := json.Unmarshal(storedResult, &prev); err != nil {
			return OperationResult{}, err
		}
		if len(storedPayload) > 0 {
			plain, err := p.Cipher.Open(userID, "syncOperation", op.OperationID, storedPayload)
			if err != nil {
				return OperationResult{}, err
			}
			prev.ServerPayload = plain
		} else if prev.Status == StatusConflict && prev.ServerVersion > 0 && !prev.ServerDeleted {
			// Older records did not retain the snapshot. A new operation ID is required.
			prev = rejectedOp(op, "REPLAY_PAYLOAD_UNAVAILABLE", "retry with a new operationId")
		}
		prev.Replayed = true
		return prev, tx.Commit(ctx)
	}
	if !errors.Is(err, pgx.ErrNoRows) {
		return OperationResult{}, err
	}

	var res OperationResult
	switch op.EntityType {
	case EntityMedicine:
		res, err = p.applyMedicine(ctx, tx, userID, &st, op)
	case EntityFavorite:
		res, err = p.applyFavorite(ctx, tx, userID, &st, op)
	case EntitySchedule:
		res, err = p.applySchedule(ctx, tx, userID, &st, op)
	case EntityDoseLog:
		res, err = p.applyDoseLog(ctx, tx, userID, &st, op)
	}
	if err != nil {
		return OperationResult{}, err
	}

	// Persist outcome for replay idempotency.
	if err := p.saveOperationResult(ctx, tx, userID, op.OperationID, reqHash, res); err != nil {
		return OperationResult{}, err
	}
	if err := tx.Commit(ctx); err != nil {
		return OperationResult{}, err
	}
	return res, nil
}

func (p *Postgres) applyMedicine(ctx context.Context, tx pgx.Tx, userID string, st *syncStateRow, op Operation) (OperationResult, error) {
	var curVer int64
	var curDeleted bool
	var curCipher []byte
	err := tx.QueryRow(ctx, `
		SELECT version, (deleted_at IS NOT NULL), payload_cipher
		FROM personal_medicines WHERE user_id=$1 AND id=$2::uuid
	`, userID, op.EntityID).Scan(&curVer, &curDeleted, &curCipher)
	exists := err == nil
	if err != nil && !errors.Is(err, pgx.ErrNoRows) {
		return OperationResult{}, err
	}

	conflictRes := func() (OperationResult, error) {
		out := OperationResult{
			OperationID:   op.OperationID,
			EntityType:    op.EntityType,
			EntityID:      op.EntityID,
			Status:        StatusConflict,
			Code:          "VERSION_CONFLICT",
			Error:         "version conflict",
			ServerVersion: curVer,
			ServerDeleted: curDeleted,
		}
		if exists && !curDeleted {
			if plain, decErr := p.Cipher.Open(userID, EntityMedicine, op.EntityID, curCipher); decErr == nil {
				out.ServerPayload = plain
			}
		}
		return out, nil
	}

	if op.Deleted {
		if !exists || curVer != op.BaseVersion {
			return conflictRes()
		}
		newVer := curVer + 1
		if _, err := tx.Exec(ctx, `
			UPDATE personal_medicines SET deleted_at=now(), version=$3, updated_at=now()
			WHERE user_id=$1 AND id=$2::uuid
		`, userID, op.EntityID, newVer); err != nil {
			return OperationResult{}, err
		}
		seq, err := p.appendChange(ctx, tx, userID, st, EntityMedicine, op.EntityID, newVer, true, nil)
		if err != nil {
			return OperationResult{}, err
		}
		return OperationResult{
			OperationID: op.OperationID, EntityType: EntityMedicine, EntityID: op.EntityID,
			Status: StatusApplied, Version: newVer, Deleted: true, Seq: seq,
		}, nil
	}

	var in medicine.Payload
	if err := decodeStrictRaw(op.Payload, &in); err != nil {
		return rejectedOp(op, "INVALID_PAYLOAD", "invalid medicine payload"), nil
	}
	valid, err := medicine.Validate(in)
	if err != nil {
		return rejectedOp(op, "INVALID_PAYLOAD", "invalid medicine payload"), nil
	}
	plain, err := json.Marshal(valid)
	if err != nil {
		return OperationResult{}, err
	}

	if op.BaseVersion == 0 {
		if exists {
			return conflictRes()
		}
		ct, err := p.Cipher.Seal(userID, EntityMedicine, op.EntityID, plain)
		if err != nil {
			return OperationResult{}, err
		}
		if err := execMedicineWrite(ctx, tx, `
			INSERT INTO personal_medicines(id, user_id, source_medicine_id, payload_cipher, version)
			VALUES($1::uuid, $2, $3, $4, 1)
		`, op.EntityID, userID, valid.SourceMedicineID, ct); err != nil {
			var pg *pgconn.PgError
			if errors.As(err, &pg) && pg.Code == "23505" && pg.ConstraintName == "personal_medicines_user_source_active" {
				return rejectedOp(op, "DUPLICATE_SOURCE", "medicine with this sourceMedicineId already exists"), nil
			}
			return OperationResult{}, err
		}
		seq, err := p.appendChange(ctx, tx, userID, st, EntityMedicine, op.EntityID, 1, false, plain)
		if err != nil {
			return OperationResult{}, err
		}
		return OperationResult{
			OperationID: op.OperationID, EntityType: EntityMedicine, EntityID: op.EntityID,
			Status: StatusApplied, Version: 1, Seq: seq,
		}, nil
	}

	if !exists || curVer != op.BaseVersion {
		return conflictRes()
	}
	newVer := curVer + 1
	ct, err := p.Cipher.Seal(userID, EntityMedicine, op.EntityID, plain)
	if err != nil {
		return OperationResult{}, err
	}
	if err := execMedicineWrite(ctx, tx, `
		UPDATE personal_medicines
		SET source_medicine_id=$3, payload_cipher=$4, version=$5, deleted_at=NULL, updated_at=now()
		WHERE user_id=$1 AND id=$2::uuid
	`, userID, op.EntityID, valid.SourceMedicineID, ct, newVer); err != nil {
		var pg *pgconn.PgError
		if errors.As(err, &pg) && pg.Code == "23505" && pg.ConstraintName == "personal_medicines_user_source_active" {
			return rejectedOp(op, "DUPLICATE_SOURCE", "medicine with this sourceMedicineId already exists"), nil
		}
		return OperationResult{}, err
	}
	seq, err := p.appendChange(ctx, tx, userID, st, EntityMedicine, op.EntityID, newVer, false, plain)
	if err != nil {
		return OperationResult{}, err
	}
	return OperationResult{
		OperationID: op.OperationID, EntityType: EntityMedicine, EntityID: op.EntityID,
		Status: StatusApplied, Version: newVer, Seq: seq,
	}, nil
}

func (p *Postgres) applyFavorite(ctx context.Context, tx pgx.Tx, userID string, st *syncStateRow, op Operation) (OperationResult, error) {
	var curVer int64
	var curDeleted bool
	var curMedID string
	err := tx.QueryRow(ctx, `
		SELECT version, (deleted_at IS NOT NULL), medicine_id::text
		FROM favorites WHERE user_id=$1 AND id=$2::uuid
	`, userID, op.EntityID).Scan(&curVer, &curDeleted, &curMedID)
	exists := err == nil
	if err != nil && !errors.Is(err, pgx.ErrNoRows) {
		return OperationResult{}, err
	}

	conflictRes := func() OperationResult {
		out := OperationResult{
			OperationID:   op.OperationID,
			EntityType:    EntityFavorite,
			EntityID:      op.EntityID,
			Status:        StatusConflict,
			Code:          "VERSION_CONFLICT",
			Error:         "version conflict",
			ServerVersion: curVer,
			ServerDeleted: curDeleted,
		}
		if exists && !curDeleted {
			b, _ := json.Marshal(favorite.Payload{MedicineID: curMedID})
			out.ServerPayload = b
		}
		return out
	}

	if op.Deleted {
		if !exists || curVer != op.BaseVersion {
			return conflictRes(), nil
		}
		newVer := curVer + 1
		if _, err := tx.Exec(ctx, `
			UPDATE favorites SET deleted_at=now(), version=$3, updated_at=now()
			WHERE user_id=$1 AND id=$2::uuid
		`, userID, op.EntityID, newVer); err != nil {
			return OperationResult{}, err
		}
		seq, err := p.appendChange(ctx, tx, userID, st, EntityFavorite, op.EntityID, newVer, true, nil)
		if err != nil {
			return OperationResult{}, err
		}
		return OperationResult{
			OperationID: op.OperationID, EntityType: EntityFavorite, EntityID: op.EntityID,
			Status: StatusApplied, Version: newVer, Deleted: true, Seq: seq,
		}, nil
	}

	var in favorite.Payload
	if err := decodeStrictRaw(op.Payload, &in); err != nil {
		return rejectedOp(op, "INVALID_PAYLOAD", "invalid favorite payload"), nil
	}
	valid, err := favorite.Validate(in)
	if err != nil {
		return rejectedOp(op, "INVALID_PAYLOAD", "invalid favorite payload"), nil
	}
	var parentOK bool
	if err := tx.QueryRow(ctx, `
		SELECT EXISTS(SELECT 1 FROM personal_medicines WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL)
	`, userID, valid.MedicineID).Scan(&parentOK); err != nil {
		return OperationResult{}, err
	}
	if !parentOK {
		return rejectedOp(op, "PARENT_NOT_FOUND", "referenced medicine not found"), nil
	}
	plain, _ := json.Marshal(valid)

	if op.BaseVersion == 0 {
		if exists {
			return conflictRes(), nil
		}
		// Check if another active favorite already points to the same medicineId (idempotent upsert semantics).
		var existingID string
		var existingVer int64
		err := tx.QueryRow(ctx, `
			SELECT id::text, version FROM favorites
			WHERE user_id=$1 AND medicine_id=$2::uuid AND deleted_at IS NULL
		`, userID, valid.MedicineID).Scan(&existingID, &existingVer)
		if err == nil {
			return OperationResult{
				OperationID: op.OperationID, EntityType: EntityFavorite, EntityID: existingID,
				Status: StatusApplied, Version: existingVer,
			}, nil
		}
		if !errors.Is(err, pgx.ErrNoRows) {
			return OperationResult{}, err
		}

		if _, err := tx.Exec(ctx, `
			INSERT INTO favorites(id, user_id, medicine_id, version)
			VALUES($1::uuid, $2, $3::uuid, 1)
		`, op.EntityID, userID, valid.MedicineID); err != nil {
			return OperationResult{}, err
		}
		seq, err := p.appendChange(ctx, tx, userID, st, EntityFavorite, op.EntityID, 1, false, plain)
		if err != nil {
			return OperationResult{}, err
		}
		return OperationResult{
			OperationID: op.OperationID, EntityType: EntityFavorite, EntityID: op.EntityID,
			Status: StatusApplied, Version: 1, Seq: seq,
		}, nil
	}

	if !exists || curVer != op.BaseVersion {
		return conflictRes(), nil
	}
	newVer := curVer + 1
	if _, err := tx.Exec(ctx, `
		UPDATE favorites SET medicine_id=$3::uuid, version=$4, deleted_at=NULL, updated_at=now()
		WHERE user_id=$1 AND id=$2::uuid
	`, userID, op.EntityID, valid.MedicineID, newVer); err != nil {
		return OperationResult{}, err
	}
	seq, err := p.appendChange(ctx, tx, userID, st, EntityFavorite, op.EntityID, newVer, false, plain)
	if err != nil {
		return OperationResult{}, err
	}
	return OperationResult{
		OperationID: op.OperationID, EntityType: EntityFavorite, EntityID: op.EntityID,
		Status: StatusApplied, Version: newVer, Seq: seq,
	}, nil
}

type scheduleSecret struct {
	DosageText string `json:"dosageText"`
}

func (p *Postgres) applySchedule(ctx context.Context, tx pgx.Tx, userID string, st *syncStateRow, op Operation) (OperationResult, error) {
	var (
		curVer     int64
		curDeleted bool
		curMedID   string
		curCipher  []byte
		curHour    int
		curMin     int
		curDays    []int16
		curStart   time.Time
		curEnd     *time.Time
		curZone    string
		curEnabled bool
	)
	err := tx.QueryRow(ctx, `
		SELECT version, (deleted_at IS NOT NULL), medicine_id::text, payload_cipher,
		       hour, minute, weekdays, start_date, end_date, zone_id, enabled
		FROM schedules WHERE user_id=$1 AND id=$2::uuid
	`, userID, op.EntityID).Scan(&curVer, &curDeleted, &curMedID, &curCipher,
		&curHour, &curMin, &curDays, &curStart, &curEnd, &curZone, &curEnabled)
	exists := err == nil
	if err != nil && !errors.Is(err, pgx.ErrNoRows) {
		return OperationResult{}, err
	}

	conflictRes := func() (OperationResult, error) {
		out := OperationResult{
			OperationID:   op.OperationID,
			EntityType:    EntitySchedule,
			EntityID:      op.EntityID,
			Status:        StatusConflict,
			Code:          "VERSION_CONFLICT",
			Error:         "version conflict",
			ServerVersion: curVer,
			ServerDeleted: curDeleted,
		}
		if exists && !curDeleted {
			plain, decErr := p.Cipher.Open(userID, EntitySchedule, op.EntityID, curCipher)
			if decErr == nil {
				var sec scheduleSecret
				if json.Unmarshal(plain, &sec) == nil {
					days := make([]int, len(curDays))
					for i, d := range curDays {
						days[i] = int(d)
					}
					var endStr *string
					if curEnd != nil {
						s := curEnd.Format("2006-01-02")
						endStr = &s
					}
					b, _ := json.Marshal(schedule.Payload{
						MedicineID: curMedID,
						DosageText: sec.DosageText,
						Hour:       curHour,
						Minute:     curMin,
						Weekdays:   days,
						StartDate:  curStart.Format("2006-01-02"),
						EndDate:    endStr,
						Enabled:    curEnabled,
						ZoneID:     curZone,
					})
					out.ServerPayload = b
				}
			}
		}
		return out, nil
	}

	if op.Deleted {
		if !exists || curVer != op.BaseVersion {
			return conflictRes()
		}
		newVer := curVer + 1
		// Soft delete preserves all related dose_logs history.
		if _, err := tx.Exec(ctx, `
			UPDATE schedules SET deleted_at=now(), enabled=false, version=$3, updated_at=now()
			WHERE user_id=$1 AND id=$2::uuid
		`, userID, op.EntityID, newVer); err != nil {
			return OperationResult{}, err
		}
		seq, err := p.appendChange(ctx, tx, userID, st, EntitySchedule, op.EntityID, newVer, true, nil)
		if err != nil {
			return OperationResult{}, err
		}
		return OperationResult{
			OperationID: op.OperationID, EntityType: EntitySchedule, EntityID: op.EntityID,
			Status: StatusApplied, Version: newVer, Deleted: true, Seq: seq,
		}, nil
	}

	var in schedule.Payload
	if err := decodeStrictRaw(op.Payload, &in); err != nil {
		return rejectedOp(op, "INVALID_PAYLOAD", "invalid schedule payload"), nil
	}
	valid, err := schedule.Validate(in)
	if err != nil {
		return rejectedOp(op, "INVALID_PAYLOAD", "invalid schedule payload"), nil
	}

	var parentOK bool
	if err := tx.QueryRow(ctx, `
		SELECT EXISTS(SELECT 1 FROM personal_medicines WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL)
	`, userID, valid.MedicineID).Scan(&parentOK); err != nil {
		return OperationResult{}, err
	}
	if !parentOK {
		return rejectedOp(op, "PARENT_NOT_FOUND", "referenced medicine not found"), nil
	}

	secBytes, _ := json.Marshal(scheduleSecret{DosageText: valid.DosageText})
	ct, err := p.Cipher.Seal(userID, EntitySchedule, op.EntityID, secBytes)
	if err != nil {
		return OperationResult{}, err
	}
	fullPlain, _ := json.Marshal(valid)
	days16 := make([]int16, len(valid.Weekdays))
	for i, d := range valid.Weekdays {
		days16[i] = int16(d)
	}
	var endArg any
	if valid.EndDate != nil {
		endArg = *valid.EndDate
	}

	if op.BaseVersion == 0 {
		if exists {
			return conflictRes()
		}
		if _, err := tx.Exec(ctx, `
			INSERT INTO schedules(id, user_id, medicine_id, payload_cipher, hour, minute, weekdays, start_date, end_date, zone_id, enabled, version)
			VALUES($1::uuid, $2, $3::uuid, $4, $5, $6, $7, $8::date, $9::date, $10, $11, 1)
		`, op.EntityID, userID, valid.MedicineID, ct, valid.Hour, valid.Minute, days16, valid.StartDate, endArg, valid.ZoneID, valid.Enabled); err != nil {
			return OperationResult{}, err
		}
		seq, err := p.appendChange(ctx, tx, userID, st, EntitySchedule, op.EntityID, 1, false, fullPlain)
		if err != nil {
			return OperationResult{}, err
		}
		return OperationResult{
			OperationID: op.OperationID, EntityType: EntitySchedule, EntityID: op.EntityID,
			Status: StatusApplied, Version: 1, Seq: seq,
		}, nil
	}

	if !exists || curVer != op.BaseVersion {
		return conflictRes()
	}
	newVer := curVer + 1
	if _, err := tx.Exec(ctx, `
		UPDATE schedules
		SET medicine_id=$3::uuid, payload_cipher=$4, hour=$5, minute=$6, weekdays=$7,
		    start_date=$8::date, end_date=$9::date, zone_id=$10, enabled=$11,
		    version=$12, deleted_at=NULL, updated_at=now()
		WHERE user_id=$1 AND id=$2::uuid
	`, userID, op.EntityID, valid.MedicineID, ct, valid.Hour, valid.Minute, days16, valid.StartDate, endArg, valid.ZoneID, valid.Enabled, newVer); err != nil {
		return OperationResult{}, err
	}
	seq, err := p.appendChange(ctx, tx, userID, st, EntitySchedule, op.EntityID, newVer, false, fullPlain)
	if err != nil {
		return OperationResult{}, err
	}
	return OperationResult{
		OperationID: op.OperationID, EntityType: EntitySchedule, EntityID: op.EntityID,
		Status: StatusApplied, Version: newVer, Seq: seq,
	}, nil
}

func (p *Postgres) applyDoseLog(ctx context.Context, tx pgx.Tx, userID string, st *syncStateRow, op Operation) (OperationResult, error) {
	var (
		curVer      int64
		curDeleted  bool
		curSchedID  string
		curSchedAt  time.Time
		curActualAt *time.Time
		curStatus   string
	)
	err := tx.QueryRow(ctx, `
		SELECT version, (deleted_at IS NOT NULL), schedule_id::text, scheduled_at, actual_taken_at, status
		FROM dose_logs WHERE user_id=$1 AND id=$2::uuid
	`, userID, op.EntityID).Scan(&curVer, &curDeleted, &curSchedID, &curSchedAt, &curActualAt, &curStatus)
	exists := err == nil
	if err != nil && !errors.Is(err, pgx.ErrNoRows) {
		return OperationResult{}, err
	}

	conflictRes := func() OperationResult {
		out := OperationResult{
			OperationID:   op.OperationID,
			EntityType:    EntityDoseLog,
			EntityID:      op.EntityID,
			Status:        StatusConflict,
			Code:          "VERSION_CONFLICT",
			Error:         "version conflict",
			ServerVersion: curVer,
			ServerDeleted: curDeleted,
		}
		if exists && !curDeleted {
			var actual *string
			if curActualAt != nil {
				s := curActualAt.UTC().Format(time.RFC3339)
				actual = &s
			}
			b, _ := json.Marshal(doselog.Payload{
				ScheduleID:    curSchedID,
				ScheduledAt:   curSchedAt.UTC().Format(time.RFC3339),
				ActualTakenAt: actual,
				Status:        curStatus,
			})
			out.ServerPayload = b
		}
		return out
	}

	if op.Deleted {
		if !exists || curVer != op.BaseVersion {
			return conflictRes(), nil
		}
		newVer := curVer + 1
		if _, err := tx.Exec(ctx, `
			UPDATE dose_logs SET deleted_at=now(), version=$3, updated_at=now()
			WHERE user_id=$1 AND id=$2::uuid
		`, userID, op.EntityID, newVer); err != nil {
			return OperationResult{}, err
		}
		seq, err := p.appendChange(ctx, tx, userID, st, EntityDoseLog, op.EntityID, newVer, true, nil)
		if err != nil {
			return OperationResult{}, err
		}
		return OperationResult{
			OperationID: op.OperationID, EntityType: EntityDoseLog, EntityID: op.EntityID,
			Status: StatusApplied, Version: newVer, Deleted: true, Seq: seq,
		}, nil
	}

	var in doselog.Payload
	if err := decodeStrictRaw(op.Payload, &in); err != nil {
		return rejectedOp(op, "INVALID_PAYLOAD", "invalid doseLog payload"), nil
	}
	parsed, err := doselog.Validate(in)
	if err != nil {
		return rejectedOp(op, "INVALID_PAYLOAD", "invalid doseLog payload"), nil
	}
	var parentOK bool
	if err := tx.QueryRow(ctx, `
		SELECT EXISTS(SELECT 1 FROM schedules WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL)
	`, userID, parsed.ScheduleID).Scan(&parentOK); err != nil {
		return OperationResult{}, err
	}
	if !parentOK {
		return rejectedOp(op, "PARENT_NOT_FOUND", "referenced schedule not found"), nil
	}
	var actualStr *string
	if parsed.ActualTakenAt != nil {
		s := parsed.ActualTakenAt.UTC().Format(time.RFC3339)
		actualStr = &s
	}
	fullPlain, _ := json.Marshal(doselog.Payload{
		ScheduleID:    parsed.ScheduleID,
		ScheduledAt:   parsed.ScheduledAt.UTC().Format(time.RFC3339),
		ActualTakenAt: actualStr,
		Status:        parsed.Status,
	})

	if op.BaseVersion == 0 {
		if exists {
			return conflictRes(), nil
		}
		// Deduplicate repeat events for the same (schedule_id, scheduled_at).
		var dupID string
		var dupVer int64
		err := tx.QueryRow(ctx, `
			SELECT id::text, version FROM dose_logs
			WHERE user_id=$1 AND schedule_id=$2::uuid AND scheduled_at=$3 AND deleted_at IS NULL
		`, userID, parsed.ScheduleID, parsed.ScheduledAt).Scan(&dupID, &dupVer)
		if err == nil {
			return OperationResult{
				OperationID: op.OperationID, EntityType: EntityDoseLog, EntityID: dupID,
				Status: StatusApplied, Version: dupVer,
			}, nil
		}
		if !errors.Is(err, pgx.ErrNoRows) {
			return OperationResult{}, err
		}

		if _, err := tx.Exec(ctx, `
			INSERT INTO dose_logs(id, user_id, schedule_id, scheduled_at, actual_taken_at, status, version)
			VALUES($1::uuid, $2, $3::uuid, $4, $5, $6, 1)
		`, op.EntityID, userID, parsed.ScheduleID, parsed.ScheduledAt, parsed.ActualTakenAt, parsed.Status); err != nil {
			return OperationResult{}, err
		}
		seq, err := p.appendChange(ctx, tx, userID, st, EntityDoseLog, op.EntityID, 1, false, fullPlain)
		if err != nil {
			return OperationResult{}, err
		}
		return OperationResult{
			OperationID: op.OperationID, EntityType: EntityDoseLog, EntityID: op.EntityID,
			Status: StatusApplied, Version: 1, Seq: seq,
		}, nil
	}

	if !exists || curVer != op.BaseVersion {
		return conflictRes(), nil
	}
	newVer := curVer + 1
	if _, err := tx.Exec(ctx, `
		UPDATE dose_logs
		SET schedule_id=$3::uuid, scheduled_at=$4, actual_taken_at=$5, status=$6,
		    version=$7, deleted_at=NULL, updated_at=now()
		WHERE user_id=$1 AND id=$2::uuid
	`, userID, op.EntityID, parsed.ScheduleID, parsed.ScheduledAt, parsed.ActualTakenAt, parsed.Status, newVer); err != nil {
		return OperationResult{}, err
	}
	seq, err := p.appendChange(ctx, tx, userID, st, EntityDoseLog, op.EntityID, newVer, false, fullPlain)
	if err != nil {
		return OperationResult{}, err
	}
	return OperationResult{
		OperationID: op.OperationID, EntityType: EntityDoseLog, EntityID: op.EntityID,
		Status: StatusApplied, Version: newVer, Seq: seq,
	}, nil
}

func (p *Postgres) ListChanges(ctx context.Context, userID, cursor string, limit int) (ChangesResponse, error) {
	if limit < 1 || limit > MaxChangesLimit {
		return ChangesResponse{}, ErrInvalid
	}
	afterSeq, cursorGeneration, err := p.Cursor.DecodePosition(userID, cursor)
	if err != nil {
		return ChangesResponse{}, err
	}

	// Read state and events from one snapshot so a concurrent wipe cannot
	// invalidate the cursor between the state check and the event query.
	tx, err := p.DB.BeginTx(ctx, pgx.TxOptions{IsoLevel: pgx.RepeatableRead, AccessMode: pgx.ReadOnly})
	if err != nil {
		return ChangesResponse{}, err
	}
	defer tx.Rollback(ctx)
	var enabled bool
	var minAvail, generation int64
	err = tx.QueryRow(ctx, `
        SELECT sync_enabled, min_available_seq, stream_generation FROM user_sync_state WHERE user_id=$1
    `, userID).Scan(&enabled, &minAvail, &generation)
	if errors.Is(err, pgx.ErrNoRows) {
		return ChangesResponse{}, ErrConsentRequired
	}
	if err != nil {
		return ChangesResponse{}, err
	}
	if !enabled {
		return ChangesResponse{}, ErrConsentRequired
	}
	if (cursor != "" && cursorGeneration != generation) || afterSeq < minAvail {
		return ChangesResponse{}, ErrCursorExpired
	}

	rows, err := tx.Query(ctx, `
		SELECT seq, entity_type, entity_id::text, version, deleted, payload_cipher, changed_at
		FROM sync_changes
		WHERE user_id=$1 AND seq > $2
		ORDER BY seq ASC
		LIMIT $3
	`, userID, afterSeq, limit+1)
	if err != nil {
		return ChangesResponse{}, err
	}
	defer rows.Close()

	changes := make([]ChangeEvent, 0)
	for rows.Next() {
		var ev ChangeEvent
		var ct []byte
		if err := rows.Scan(&ev.Seq, &ev.EntityType, &ev.EntityID, &ev.Version, &ev.Deleted, &ct, &ev.ChangedAt); err != nil {
			return ChangesResponse{}, err
		}
		if !ev.Deleted {
			plain, err := p.Cipher.Open(userID, ev.EntityType, ev.EntityID, ct)
			if err != nil {
				return ChangesResponse{}, err
			}
			ev.Payload = plain
		}
		changes = append(changes, ev)
	}
	if err := rows.Err(); err != nil {
		return ChangesResponse{}, err
	}

	hasMore := false
	if len(changes) > limit {
		hasMore = true
		changes = changes[:limit]
	}
	lastSeq := afterSeq
	if len(changes) > 0 {
		lastSeq = changes[len(changes)-1].Seq
	}
	return ChangesResponse{
		Changes:    changes,
		NextCursor: p.Cursor.EncodePosition(userID, lastSeq, generation),
		HasMore:    hasMore,
	}, nil
}

// --- REST service adapters sharing the exact same tables, encryption, and change log ---

func (p *Postgres) ListMedicines(ctx context.Context, userID string, limit, offset int) ([]medicine.Medicine, bool, error) {
	rows, err := p.DB.Query(ctx, `
		SELECT id::text, source_medicine_id, payload_cipher, version, updated_at
		FROM personal_medicines
		WHERE user_id=$1 AND deleted_at IS NULL
		ORDER BY updated_at DESC, id ASC
		LIMIT $2 OFFSET $3
	`, userID, limit+1, offset)
	if err != nil {
		return nil, false, err
	}
	defer rows.Close()

	var out []medicine.Medicine
	for rows.Next() {
		var id, src string
		var ct []byte
		var ver int64
		var upd time.Time
		if err := rows.Scan(&id, &src, &ct, &ver, &upd); err != nil {
			return nil, false, err
		}
		plain, err := p.Cipher.Open(userID, EntityMedicine, id, ct)
		if err != nil {
			return nil, false, err
		}
		var pl medicine.Payload
		if err := json.Unmarshal(plain, &pl); err != nil {
			return nil, false, err
		}
		out = append(out, medicine.Medicine{
			ID: id, SourceMedicineID: src, Source: pl.Source, Name: pl.Name, Generic: pl.Generic,
			Manufacturer: pl.Manufacturer, Form: pl.Form, Ingredients: pl.Ingredients,
			RegistrationNumber: pl.RegistrationNumber, Country: pl.Country,
			RegistrationExpiryDate: pl.RegistrationExpiryDate, RegistrationStatus: pl.RegistrationStatus,
			Indications: pl.Indications, Warnings: pl.Warnings,
			Contraindications: pl.Contraindications, Version: ver, UpdatedAt: upd,
		})
	}
	if err := rows.Err(); err != nil {
		return nil, false, err
	}
	hasMore := len(out) > limit
	if hasMore {
		out = out[:limit]
	}
	return out, hasMore, nil
}

func (p *Postgres) GetMedicine(ctx context.Context, userID, id string) (medicine.Medicine, error) {
	var src string
	var ct []byte
	var ver int64
	var upd time.Time
	err := p.DB.QueryRow(ctx, `
		SELECT source_medicine_id, payload_cipher, version, updated_at
		FROM personal_medicines
		WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL
	`, userID, id).Scan(&src, &ct, &ver, &upd)
	if errors.Is(err, pgx.ErrNoRows) {
		return medicine.Medicine{}, medicine.ErrNotFound
	}
	if err != nil {
		return medicine.Medicine{}, err
	}
	plain, err := p.Cipher.Open(userID, EntityMedicine, id, ct)
	if err != nil {
		return medicine.Medicine{}, err
	}
	var pl medicine.Payload
	if err := json.Unmarshal(plain, &pl); err != nil {
		return medicine.Medicine{}, err
	}
	return medicine.Medicine{
		ID: id, SourceMedicineID: src, Source: pl.Source, Name: pl.Name, Generic: pl.Generic,
		Manufacturer: pl.Manufacturer, Form: pl.Form, Ingredients: pl.Ingredients,
		RegistrationNumber: pl.RegistrationNumber, Country: pl.Country,
		RegistrationExpiryDate: pl.RegistrationExpiryDate, RegistrationStatus: pl.RegistrationStatus,
		Indications: pl.Indications, Warnings: pl.Warnings,
		Contraindications: pl.Contraindications, Version: ver, UpdatedAt: upd,
	}, nil
}

func (p *Postgres) CreateMedicine(ctx context.Context, userID, id string, pl medicine.Payload) (medicine.Medicine, error) {
	raw, _ := json.Marshal(pl)
	opID, err := httputil.NewUUID()
	if err != nil {
		return medicine.Medicine{}, err
	}
	res, err := p.applySingle(ctx, userID, Operation{
		OperationID: opID, EntityType: EntityMedicine, EntityID: id, BaseVersion: 0, Payload: raw,
	})
	if errors.Is(err, ErrConsentRequired) {
		return medicine.Medicine{}, medicine.ErrConsentRequired
	}
	if err != nil {
		return medicine.Medicine{}, err
	}
	if res.Status == StatusConflict || res.Code == "DUPLICATE_SOURCE" {
		return medicine.Medicine{}, medicine.ErrConflict
	}
	if res.Status != StatusApplied {
		return medicine.Medicine{}, medicine.ErrInvalid
	}
	return p.GetMedicine(ctx, userID, id)
}

func (p *Postgres) DeleteMedicine(ctx context.Context, userID, id string, version int64) error {
	if version == 0 {
		err := p.DB.QueryRow(ctx, `
			SELECT version FROM personal_medicines
			WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL
		`, userID, id).Scan(&version)
		if errors.Is(err, pgx.ErrNoRows) {
			return medicine.ErrNotFound
		}
		if err != nil {
			return err
		}
	}
	opID, err := httputil.NewUUID()
	if err != nil {
		return err
	}
	res, err := p.applySingle(ctx, userID, Operation{
		OperationID: opID, EntityType: EntityMedicine, EntityID: id, BaseVersion: version, Deleted: true,
	})
	if errors.Is(err, ErrConsentRequired) {
		return medicine.ErrConsentRequired
	}
	if err != nil {
		return err
	}
	if res.Status == StatusConflict {
		return medicine.ErrConflict
	}
	return nil
}

func (p *Postgres) ListFavorites(ctx context.Context, userID string) ([]favorite.Favorite, error) {
	rows, err := p.DB.Query(ctx, `
		SELECT id::text, medicine_id::text, version, updated_at
		FROM favorites
		WHERE user_id=$1 AND deleted_at IS NULL
		ORDER BY updated_at DESC, id ASC
	`, userID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []favorite.Favorite
	for rows.Next() {
		var f favorite.Favorite
		if err := rows.Scan(&f.ID, &f.MedicineID, &f.Version, &f.UpdatedAt); err != nil {
			return nil, err
		}
		out = append(out, f)
	}
	return out, rows.Err()
}

func (p *Postgres) AddFavorite(ctx context.Context, userID, id, medID string) (favorite.Favorite, error) {
	raw, _ := json.Marshal(favorite.Payload{MedicineID: medID})
	opID, err := httputil.NewUUID()
	if err != nil {
		return favorite.Favorite{}, err
	}
	res, err := p.applySingle(ctx, userID, Operation{
		OperationID: opID, EntityType: EntityFavorite, EntityID: id, BaseVersion: 0, Payload: raw,
	})
	if errors.Is(err, ErrConsentRequired) {
		return favorite.Favorite{}, favorite.ErrConsentRequired
	}
	if err != nil {
		return favorite.Favorite{}, err
	}
	if res.Status == StatusConflict {
		return favorite.Favorite{}, favorite.ErrConflict
	}
	if res.Code == "PARENT_NOT_FOUND" {
		return favorite.Favorite{}, favorite.ErrNotFound
	}
	if res.Status != StatusApplied {
		return favorite.Favorite{}, favorite.ErrInvalid
	}
	var out favorite.Favorite
	err = p.DB.QueryRow(ctx, `
		SELECT id::text, medicine_id::text, version, updated_at
		FROM favorites WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL
	`, userID, res.EntityID).Scan(&out.ID, &out.MedicineID, &out.Version, &out.UpdatedAt)
	return out, err
}

func (p *Postgres) DeleteFavorite(ctx context.Context, userID, id string) error {
	var version int64
	err := p.DB.QueryRow(ctx, `
		SELECT version FROM favorites WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL
	`, userID, id).Scan(&version)
	if errors.Is(err, pgx.ErrNoRows) {
		return favorite.ErrNotFound
	}
	if err != nil {
		return err
	}
	opID, err := httputil.NewUUID()
	if err != nil {
		return err
	}
	res, err := p.applySingle(ctx, userID, Operation{
		OperationID: opID, EntityType: EntityFavorite, EntityID: id, BaseVersion: version, Deleted: true,
	})
	if errors.Is(err, ErrConsentRequired) {
		return favorite.ErrConsentRequired
	}
	if err != nil {
		return err
	}
	if res.Status == StatusConflict {
		return favorite.ErrConflict
	}
	return nil
}

func (p *Postgres) ListSchedules(ctx context.Context, userID string) ([]schedule.Schedule, error) {
	rows, err := p.DB.Query(ctx, `
		SELECT id::text, medicine_id::text, payload_cipher, hour, minute, weekdays,
		       start_date, end_date, zone_id, enabled, version, updated_at
		FROM schedules
		WHERE user_id=$1 AND deleted_at IS NULL
		ORDER BY hour ASC, minute ASC, id ASC
	`, userID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []schedule.Schedule
	for rows.Next() {
		s, err := p.readScheduleRow(userID, rows)
		if err != nil {
			return nil, err
		}
		out = append(out, s)
	}
	return out, rows.Err()
}

func (p *Postgres) readScheduleRow(userID string, row interface{ Scan(...any) error }) (schedule.Schedule, error) {
	var (
		s     schedule.Schedule
		ct    []byte
		days  []int16
		start time.Time
		end   *time.Time
	)
	if err := row.Scan(&s.ID, &s.MedicineID, &ct, &s.Hour, &s.Minute, &days, &start, &end, &s.ZoneID, &s.Enabled, &s.Version, &s.UpdatedAt); err != nil {
		return s, err
	}
	plain, err := p.Cipher.Open(userID, EntitySchedule, s.ID, ct)
	if err != nil {
		return s, err
	}
	var sec scheduleSecret
	if err := json.Unmarshal(plain, &sec); err != nil {
		return s, err
	}
	s.DosageText = sec.DosageText
	s.Weekdays = make([]int, len(days))
	for i, d := range days {
		s.Weekdays[i] = int(d)
	}
	s.StartDate = start.Format("2006-01-02")
	if end != nil {
		es := end.Format("2006-01-02")
		s.EndDate = &es
	}
	return s, nil
}

func (p *Postgres) getSchedule(ctx context.Context, userID, id string) (schedule.Schedule, error) {
	row := p.DB.QueryRow(ctx, `
		SELECT id::text, medicine_id::text, payload_cipher, hour, minute, weekdays,
		       start_date, end_date, zone_id, enabled, version, updated_at
		FROM schedules WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL
	`, userID, id)
	s, err := p.readScheduleRow(userID, row)
	if errors.Is(err, pgx.ErrNoRows) {
		return s, schedule.ErrNotFound
	}
	return s, err
}

func (p *Postgres) CreateSchedule(ctx context.Context, userID, id string, pl schedule.Payload) (schedule.Schedule, error) {
	raw, _ := json.Marshal(pl)
	opID, err := httputil.NewUUID()
	if err != nil {
		return schedule.Schedule{}, err
	}
	res, err := p.applySingle(ctx, userID, Operation{
		OperationID: opID, EntityType: EntitySchedule, EntityID: id, BaseVersion: 0, Payload: raw,
	})
	if errors.Is(err, ErrConsentRequired) {
		return schedule.Schedule{}, schedule.ErrConsentRequired
	}
	if err != nil {
		return schedule.Schedule{}, err
	}
	if res.Status == StatusConflict {
		return schedule.Schedule{}, schedule.ErrConflict
	}
	if res.Code == "PARENT_NOT_FOUND" {
		return schedule.Schedule{}, schedule.ErrNotFound
	}
	if res.Status != StatusApplied {
		return schedule.Schedule{}, schedule.ErrInvalid
	}
	return p.getSchedule(ctx, userID, id)
}

func (p *Postgres) UpdateSchedule(ctx context.Context, userID, id string, baseVersion int64, pl schedule.Payload) (schedule.Schedule, error) {
	raw, _ := json.Marshal(pl)
	opID, err := httputil.NewUUID()
	if err != nil {
		return schedule.Schedule{}, err
	}
	res, err := p.applySingle(ctx, userID, Operation{
		OperationID: opID, EntityType: EntitySchedule, EntityID: id, BaseVersion: baseVersion, Payload: raw,
	})
	if errors.Is(err, ErrConsentRequired) {
		return schedule.Schedule{}, schedule.ErrConsentRequired
	}
	if err != nil {
		return schedule.Schedule{}, err
	}
	if res.Status == StatusConflict {
		return schedule.Schedule{}, schedule.ErrConflict
	}
	if res.Code == "PARENT_NOT_FOUND" {
		return schedule.Schedule{}, schedule.ErrNotFound
	}
	if res.Status != StatusApplied {
		return schedule.Schedule{}, schedule.ErrInvalid
	}
	return p.getSchedule(ctx, userID, id)
}

func (p *Postgres) DeleteSchedule(ctx context.Context, userID, id string, baseVersion int64) error {
	if baseVersion == 0 {
		err := p.DB.QueryRow(ctx, `
			SELECT version FROM schedules WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL
		`, userID, id).Scan(&baseVersion)
		if errors.Is(err, pgx.ErrNoRows) {
			return schedule.ErrNotFound
		}
		if err != nil {
			return err
		}
	}
	opID, err := httputil.NewUUID()
	if err != nil {
		return err
	}
	res, err := p.applySingle(ctx, userID, Operation{
		OperationID: opID, EntityType: EntitySchedule, EntityID: id, BaseVersion: baseVersion, Deleted: true,
	})
	if errors.Is(err, ErrConsentRequired) {
		return schedule.ErrConsentRequired
	}
	if err != nil {
		return err
	}
	if res.Status == StatusConflict {
		return schedule.ErrConflict
	}
	return nil
}

func (p *Postgres) ListDoseLogs(ctx context.Context, userID string, f doselog.Filter) ([]doselog.DoseLog, bool, error) {
	query := "SELECT id::text, schedule_id::text, scheduled_at, actual_taken_at, status, version, updated_at FROM dose_logs WHERE user_id=$1 AND deleted_at IS NULL"
	args := []any{userID}
	idx := 2
	if f.ScheduleID != "" {
		query += " AND schedule_id=$" + strconv.Itoa(idx) + "::uuid"
		args = append(args, f.ScheduleID)
		idx++
	}
	if f.From != nil {
		query += " AND scheduled_at >= $" + strconv.Itoa(idx)
		args = append(args, *f.From)
		idx++
	}
	if f.To != nil {
		query += " AND scheduled_at <= $" + strconv.Itoa(idx)
		args = append(args, *f.To)
		idx++
	}
	query += " ORDER BY scheduled_at DESC, id ASC LIMIT $" + strconv.Itoa(idx) + " OFFSET $" + strconv.Itoa(idx+1)
	args = append(args, f.Limit+1, f.Offset)

	rows, err := p.DB.Query(ctx, query, args...)
	if err != nil {
		return nil, false, err
	}
	defer rows.Close()
	var out []doselog.DoseLog
	for rows.Next() {
		var d doselog.DoseLog
		if err := rows.Scan(&d.ID, &d.ScheduleID, &d.ScheduledAt, &d.ActualTakenAt, &d.Status, &d.Version, &d.UpdatedAt); err != nil {
			return nil, false, err
		}
		out = append(out, d)
	}
	if err := rows.Err(); err != nil {
		return nil, false, err
	}
	hasMore := len(out) > f.Limit
	if hasMore {
		out = out[:f.Limit]
	}
	return out, hasMore, nil
}

func (p *Postgres) RecordDoseLog(ctx context.Context, userID, id string, parsed doselog.Parsed) (doselog.DoseLog, error) {
	var actual *string
	if parsed.ActualTakenAt != nil {
		s := parsed.ActualTakenAt.UTC().Format(time.RFC3339)
		actual = &s
	}
	raw, _ := json.Marshal(doselog.Payload{
		ScheduleID:    parsed.ScheduleID,
		ScheduledAt:   parsed.ScheduledAt.UTC().Format(time.RFC3339),
		ActualTakenAt: actual,
		Status:        parsed.Status,
	})
	opID, err := httputil.NewUUID()
	if err != nil {
		return doselog.DoseLog{}, err
	}
	res, err := p.applySingle(ctx, userID, Operation{
		OperationID: opID, EntityType: EntityDoseLog, EntityID: id, BaseVersion: 0, Payload: raw,
	})
	if errors.Is(err, ErrConsentRequired) {
		return doselog.DoseLog{}, doselog.ErrConsentRequired
	}
	if err != nil {
		return doselog.DoseLog{}, err
	}
	if res.Status == StatusConflict {
		return doselog.DoseLog{}, doselog.ErrConflict
	}
	if res.Code == "PARENT_NOT_FOUND" {
		return doselog.DoseLog{}, doselog.ErrNotFound
	}
	if res.Status != StatusApplied {
		return doselog.DoseLog{}, doselog.ErrInvalid
	}
	var out doselog.DoseLog
	err = p.DB.QueryRow(ctx, `
		SELECT id::text, schedule_id::text, scheduled_at, actual_taken_at, status, version, updated_at
		FROM dose_logs WHERE user_id=$1 AND id=$2::uuid AND deleted_at IS NULL
	`, userID, res.EntityID).Scan(&out.ID, &out.ScheduleID, &out.ScheduledAt, &out.ActualTakenAt, &out.Status, &out.Version, &out.UpdatedAt)
	return out, err
}
