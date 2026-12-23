CREATE TABLE user_sync_state (
    user_id text PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    sync_enabled boolean NOT NULL DEFAULT false,
    consent_version bigint NOT NULL DEFAULT 1 CHECK (consent_version > 0),
    consent_updated_at timestamptz,
    next_seq bigint NOT NULL DEFAULT 0 CHECK (next_seq >= 0),
    min_available_seq bigint NOT NULL DEFAULT 0 CHECK (min_available_seq >= 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);
