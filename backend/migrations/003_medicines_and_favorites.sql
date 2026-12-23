CREATE TABLE personal_medicines (
    id uuid PRIMARY KEY,
    user_id text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source_medicine_id text NOT NULL DEFAULT '',
    payload_cipher bytea NOT NULL,
    version bigint NOT NULL DEFAULT 1 CHECK (version > 0),
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, id)
);

CREATE UNIQUE INDEX personal_medicines_user_source_active
    ON personal_medicines(user_id, source_medicine_id)
    WHERE deleted_at IS NULL AND source_medicine_id <> '';

CREATE INDEX personal_medicines_user_updated
    ON personal_medicines(user_id, updated_at DESC, id);

CREATE TABLE favorites (
    id uuid PRIMARY KEY,
    user_id text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    medicine_id uuid NOT NULL,
    version bigint NOT NULL DEFAULT 1 CHECK (version > 0),
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, id),
    FOREIGN KEY (user_id, medicine_id) REFERENCES personal_medicines(user_id, id)
);

CREATE UNIQUE INDEX favorites_user_medicine_active
    ON favorites(user_id, medicine_id)
    WHERE deleted_at IS NULL;

CREATE INDEX favorites_user_updated
    ON favorites(user_id, updated_at DESC, id);
