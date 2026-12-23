CREATE TABLE sync_operations (
    user_id text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    operation_id uuid NOT NULL,
    request_hash bytea NOT NULL,
    result_json jsonb NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, operation_id)
);

CREATE INDEX sync_operations_created
    ON sync_operations(user_id, created_at DESC);

CREATE TABLE sync_changes (
    user_id text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    seq bigint NOT NULL CHECK (seq > 0),
    entity_type text NOT NULL CHECK (entity_type IN ('medicine', 'favorite', 'schedule', 'doseLog')),
    entity_id uuid NOT NULL,
    version bigint NOT NULL CHECK (version > 0),
    deleted boolean NOT NULL DEFAULT false,
    payload_cipher bytea,
    changed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, seq),
    CHECK ((deleted = true AND payload_cipher IS NULL) OR (deleted = false AND payload_cipher IS NOT NULL))
);

CREATE INDEX sync_changes_user_entity
    ON sync_changes(user_id, entity_type, entity_id, seq DESC);
