CREATE TABLE schedules (
    id uuid PRIMARY KEY,
    user_id text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    medicine_id uuid NOT NULL,
    payload_cipher bytea NOT NULL,
    hour smallint NOT NULL CHECK (hour BETWEEN 0 AND 23),
    minute smallint NOT NULL CHECK (minute BETWEEN 0 AND 59),
    weekdays smallint[] NOT NULL CHECK (
        cardinality(weekdays) > 0
        AND weekdays <@ ARRAY[1,2,3,4,5,6,7]::smallint[]
    ),
    start_date date NOT NULL,
    end_date date CHECK (end_date IS NULL OR end_date >= start_date),
    zone_id text NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    version bigint NOT NULL DEFAULT 1 CHECK (version > 0),
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, id),
    FOREIGN KEY (user_id, medicine_id) REFERENCES personal_medicines(user_id, id)
);

CREATE INDEX schedules_user_active_time
    ON schedules(user_id, hour, minute, id)
    WHERE deleted_at IS NULL;

CREATE INDEX schedules_user_medicine
    ON schedules(user_id, medicine_id);

CREATE TABLE dose_logs (
    id uuid PRIMARY KEY,
    user_id text NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    schedule_id uuid NOT NULL,
    scheduled_at timestamptz NOT NULL,
    actual_taken_at timestamptz,
    status text NOT NULL CHECK (status IN ('taken', 'skipped', 'missed')),
    version bigint NOT NULL DEFAULT 1 CHECK (version > 0),
    deleted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, id),
    FOREIGN KEY (user_id, schedule_id) REFERENCES schedules(user_id, id)
);

CREATE UNIQUE INDEX dose_logs_unique_event_active
    ON dose_logs(user_id, schedule_id, scheduled_at)
    WHERE deleted_at IS NULL;

CREATE INDEX dose_logs_user_scheduled
    ON dose_logs(user_id, scheduled_at DESC, id);

CREATE INDEX dose_logs_user_schedule_scheduled
    ON dose_logs(user_id, schedule_id, scheduled_at DESC);
