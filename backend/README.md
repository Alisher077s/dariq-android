# DariQ Backend Service

Go HTTP REST API and PostgreSQL backend for registration, sessions, profiles, personal medicines, favorites, medication schedules, dose history, administrator auditing, and offline-first Room synchronization.

Full OpenAPI specification: [`openapi.yaml`](openapi.yaml).
Synchronization protocol and team integration guide: [`../docs/BACKEND_SYNC.md`](../docs/BACKEND_SYNC.md).

## Architecture

```text
backend/
  cmd/api/              HTTP server entrypoint, TLS checks, graceful shutdown, session cleanup
  cmd/migrate/          Transactional schema migration CLI
  cmd/create-admin/     One-shot admin account creation CLI (never promotes existing users)
  migrations/           Embedded SQL migrations 001..007 (never edit already-applied migrations)
  internal/config/      PostgreSQL connection pool settings and HKDF-derived encryption keys
  internal/crypto/      Versioned AES-256-GCM envelope cipher bound to (userID, entityType, entityID)
  internal/httputil/    Strict JSON decoding, UUID validation, bounded rate limiter, error helpers
  internal/metrics/     Lock-free non-PII operational counters
  internal/migrate/     Shared migration runner with advisory lock and readiness check
  internal/health/      /readyz probe handler with bounded timeout
  internal/profile/     Auth (Argon2id + opaque sessions), profiles, admin panel, audit events
  internal/medicine/    Personal medicine snapshot model, validation, and REST handlers
  internal/favorite/    Favorite model, validation, and REST handlers
  internal/schedule/    Schedule model, ISO weekday/date/timezone validation, and REST handlers
  internal/doselog/     Dose log model, status validation, filters, and REST handlers
  internal/sync/        Consent, HMAC owner-bound cursors, transactional batch sync & change log
  internal/server/      Unified HTTP router wiring all routes and probes
```

## Local development

Requirements: Go 1.24+ and PostgreSQL 16/17. The optional Compose file starts a local PostgreSQL 17 instance.

From the repository root:

```sh
export DARIQ_DB_PASSWORD="$(openssl rand -hex 24)"
export DARIQ_PROFILE_KEY="$(openssl rand -base64 32)"
export DATABASE_URL="postgres://dariq:${DARIQ_DB_PASSWORD}@127.0.0.1:5432/dariq?sslmode=disable"
docker compose -f backend/compose.yml up -d --wait
cd backend
go run ./cmd/migrate
go run ./cmd/api
```

Optional dedicated encryption keys (otherwise distinct domain-separated subkeys are derived automatically from `DARIQ_PROFILE_KEY`):

- `DARIQ_SYNC_KEY`: 32-byte base64 key for encrypting personal medicine and schedule payloads.
- `DARIQ_CURSOR_KEY`: 32-byte base64 key for HMAC-binding sync cursors to their owner.
- `DARIQ_EGOV_API_KEY`: optional developer key for the public Kazakhstan medicine register proxy. Keep it in the Go server environment; never add it to Android or Git. Without it, Kazakhstan register search returns `CATALOG_NOT_CONFIGURED`.

The default listener is `127.0.0.1:8080`. The Android debug build reaches it from the standard emulator at `10.0.2.2:8080`.

Create an administrator in a separate terminal with the same environment variables (password 12–128 bytes):

```sh
export DARIQ_ADMIN_EMAIL="admin@example.test"
read -rs DARIQ_ADMIN_PASSWORD
export DARIQ_ADMIN_PASSWORD
go run ./cmd/create-admin
unset DARIQ_ADMIN_PASSWORD
```

## API routes

All routes under `/api/v1` (except `register` and `login`) require `Authorization: Bearer <token>`.

| Method | Route | Access | Purpose |
| --- | --- | --- | --- |
| GET | `/healthz` | Public | Process liveness |
| GET | `/readyz` | Public | Database ping + latest migration version (`7`) check |
| GET | `/api/v1/catalog/kz?q=` | Public, rate limited | Search the Kazakhstan state medicine register through data.egov.kz; returns at most 20 records and never pharmacy prices |
| POST | `/api/v1/auth/register` | Public | Create user account and session |
| POST | `/api/v1/auth/login` | Public | Authenticate user and issue session |
| POST | `/api/v1/auth/logout` | Session | Revoke current session |
| GET, PUT | `/api/v1/users/me` | Owner | Read/update profile (optimistic `version`) |
| GET | `/api/v1/admin/users?offset=0` | Admin | List users (audited) |
| GET, PUT | `/api/v1/admin/users/{id}` | Admin | Read/update user without changing consent (audited) |
| POST | `/api/v1/admin/users/{id}/block`, `/unblock` | Admin | Block or unblock a non-admin account; blocking ends its sessions (audited) |
| GET | `/api/v1/admin/audit?offset=0` | Admin | Who did what to which account and when; never profile values |
| GET | `/api/v1/admin/metrics` | Admin | Non-PII operational counters snapshot |
| GET, PUT | `/api/v1/sync/consent` | Owner | Read/update explicit cloud sync consent (`deleteCloudData`) |
| DELETE | `/api/v1/sync/data` | Owner | Permanently delete synced cloud records |
| POST | `/api/v1/sync` | Owner + consent | Idempotent batch sync (max 50 ops, partial success) |
| GET | `/api/v1/sync/changes?cursor=&limit=` | Owner + consent | Ordered change log with tombstones (`410` on expired cursor) |
| GET, POST | `/api/v1/medicines` | Owner (+ consent on write) | List/create personal medicine snapshots |
| GET, DELETE | `/api/v1/medicines/{id}` | Owner (+ consent on write) | Read/soft-delete medicine snapshot |
| GET, POST | `/api/v1/favorites` | Owner (+ consent on write) | List/add favorites idempotently |
| DELETE | `/api/v1/favorites/{id}` | Owner + consent | Soft-delete favorite |
| GET, POST | `/api/v1/schedules` | Owner (+ consent on write) | List/create schedules (ISO weekdays 1–7, dates, `zoneId`) |
| PATCH, DELETE | `/api/v1/schedules/{id}` | Owner + consent | Update (version check) / soft-delete preserving dose logs |
| GET, POST | `/api/v1/dose-logs` | Owner (+ consent on write) | List filtered history / record idempotent dose events |

## Migrations

| Version | File | Description |
| --- | --- | --- |
| 1 | `001_initial.sql` | `users`, `sessions`, `audit_events` (immutable) |
| 2 | `002_sync_consent_and_metadata.sql` | `user_sync_state` (explicit consent, monotonic `next_seq`, `min_available_seq`) |
| 3 | `003_medicines_and_favorites.sql` | `personal_medicines`, `favorites` with composite `(user_id, ...)` FKs |
| 4 | `004_schedules_and_dose_logs.sql` | `schedules` (soft delete), `dose_logs` (no cascade delete, unique event index) |
| 5 | `005_sync_operations_and_changes.sql` | `sync_operations` (idempotency), `sync_changes` (ordered snapshots/tombstones) |
| 6 | `006_sync_recovery.sql` | Stream generations and encrypted conflict replay snapshots |
| 7 | `007_account_block.sql` | Account block state and append-only administrator audit actions |

Run migrations safely on clean or existing databases (protected by `pg_advisory_xact_lock`):

```sh
cd backend
go run ./cmd/migrate
```

## Security & data boundaries

- **Separate consents**: `profile.shareHealth` governs profile IIN/conditions/medicines and admin visibility. Cloud sync consent (`user_sync_state.sync_enabled`) is completely separate and defaults to `false`.
- **Encryption at rest**: Profile payloads use AES-256-GCM bound to `user_id`. Sync payloads (`personal_medicines`, `schedules.dosageText`, `sync_changes`) use versioned AES-256-GCM (`0x01 || nonce || ct`) with length-prefixed AAD `(userID, entityType, entityID)`.
- **No plaintext in logs or operations table**: `sync_operations.result_json` omits `serverPayload`. Audit events record only actor, subject, and action name.
- **Composite ownership FKs**: PostgreSQL structurally forbids referencing another user's medicine or schedule.
- **No silent overwrites**: Version conflicts return `conflict` with `serverVersion` and `serverPayload` so the user decides.
- **Sessions**: 32 random bytes (`base64.RawURLEncoding`), SHA-256 hashed in DB, 12h TTL, revoked on logout, purged hourly.

## Backups and key recovery

- Back up PostgreSQL using `pg_dump --format=custom` to encrypted storage outside Git.
- Back up `DARIQ_PROFILE_KEY` (and optional `DARIQ_SYNC_KEY` / `DARIQ_CURSOR_KEY`) in a secret manager. Losing an encryption key makes stored ciphertexts unrecoverable by design.
- To verify recovery, restore the dump into a disposable database, configure the backed-up keys, run `go run ./cmd/migrate`, and check `GET /readyz`.

## Testing

```sh
cd backend
go fmt ./...
go vet ./...
go test -race ./...
```

To run PostgreSQL integration tests (migrations, upgrade from v1, concurrency, rollback, sync, conflicts, idempotency, ownership isolation, encryption at rest):

```sh
export DARIQ_TEST_DATABASE_URL="postgres://user:pass@127.0.0.1:5432/dariq_test?sslmode=disable"
go test -v -race -count=1 ./...
```

## Deployment & limitations

- Always deploy behind HTTPS (or configure `DARIQ_TLS_CERT` and `DARIQ_TLS_KEY`).
- Rate limits are process-local (`httputil.Limiter`); use a reverse proxy or distributed store for multi-replica deployments.
- This is an educational implementation; use only synthetic data for demonstrations and development.
- Refresh tokens are not yet enabled; the API keeps existing opaque 12h sessions pending coordination with the Android profile owner.
