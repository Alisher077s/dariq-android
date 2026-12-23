-- Invalidate old cursors after a cloud wipe and protect replayed conflict snapshots.
ALTER TABLE user_sync_state ADD COLUMN stream_generation bigint NOT NULL DEFAULT 0 CHECK (stream_generation >= 0);
ALTER TABLE sync_operations ADD COLUMN server_payload_cipher bytea;
