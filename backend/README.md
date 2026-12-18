# DariQ profile service

Go HTTP API for registration, sessions, profiles and the administrator panel. PostgreSQL stores encrypted profile payloads, password hashes, session hashes and audit events.

## Local development

Requirements are Go 1.24+ and PostgreSQL. The optional Compose file starts a local database.

From the repository root, set a database password and create a profile key. Keep the key in a secure secret store if the database will be reused.

```sh
export DARIQ_DB_PASSWORD="$(openssl rand -hex 24)"
export DARIQ_PROFILE_KEY="$(openssl rand -base64 32)"
export DATABASE_URL="postgres://dariq:${DARIQ_DB_PASSWORD}@127.0.0.1:5432/dariq?sslmode=disable"
docker compose -f backend/compose.yml up -d --wait
cd backend
go run ./cmd/migrate
go run ./cmd/api
```

The default listener is `127.0.0.1:8080`. The Android debug build reaches it from the standard emulator at `10.0.2.2:8080`. A physical device needs a reachable HTTPS endpoint. Release builds take `-PDARIQ_API_BASE_URL=https://your-host` and disable cleartext traffic. An empty release URL disables profile requests.

Create an administrator in a separate terminal with the same database and key environment. Use a unique password of 12–128 bytes. Existing accounts are never promoted by this command.

```sh
export DARIQ_ADMIN_EMAIL="admin@example.test"
read -rs DARIQ_ADMIN_PASSWORD
export DARIQ_ADMIN_PASSWORD
go run ./cmd/create-admin
unset DARIQ_ADMIN_PASSWORD
```

## API

All routes are under `/api/v1`. Authenticated routes use `Authorization: Bearer <token>`.

| Method | Route | Access |
| --- | --- | --- |
| POST | /auth/register | Public, creates a user |
| POST | /auth/login | Public |
| POST | /auth/logout | Session |
| GET, PUT | /users/me | Session owner |
| GET | /admin/users?offset=0 | Admin |
| GET, PUT | /admin/users/{id} | Admin |

Updates include a `profile` object and the current `version`. A stale version returns 409. The profile contains `firstName`, `lastName`, `iin`, `medicines`, `conditions` and `shareHealth`. Health fields require explicit consent. Withdrawing consent removes those fields when the profile is saved. Administrators cannot change consent. Administrator reads and updates are audited without recording health values in the audit table.

## Data boundaries

The profile service stores IIN, medicines and self-reported conditions only when the user consents. IIN validation checks 12 ASCII digits only. DariQ does not verify identity or diagnose illness. Local schedules and dose logs are separated by account in Room and remain on the device. They are not automatically synced to the server. The user can explicitly copy saved medicine names into the shared profile. The earlier unscoped `dariq.db` is left untouched and is not automatically assigned to an account.

Profile payloads use AES-256-GCM with the user ID as associated data. Passwords use Argon2id. Sessions are random, stored as hashes on the server, and expire after 12 hours. Android stores the session token encrypted with Android Keystore. Room databases are protected by the app sandbox and are not independently encrypted.

## Deployment and limitations

Use HTTPS, a private database, a managed secret store and restricted database credentials. Set `DARIQ_TLS_CERT` and `DARIQ_TLS_KEY` for direct TLS, or set `DARIQ_BEHIND_TLS_PROXY=1` only when a trusted TLS proxy actually protects the listener. Keep the profile key stable and backed up securely. Plan key rotation, database backups, retention/deletion, monitoring and recovery before production use.

This is an educational implementation. Before collecting real IIN or medical data, arrange a Kazakhstan-specific privacy and security review covering consent, data location, access controls and retention. Use synthetic data for demonstrations. Rate limits are process-local and use the connection address. Configure trusted proxy and distributed rate limiting at deployment.

## Tests

```sh
go test ./...
go test -race ./...
```

The HTTP tests use an in-memory store. To run the PostgreSQL integration test, set `DARIQ_TEST_DATABASE_URL` to a disposable database whose user can create and drop schemas. The test creates a random temporary schema and removes it afterward.

## Operations

`GET /healthz` reports process liveness. `GET /readyz` checks database access and migration version 1. The server removes expired sessions on startup and hourly, and allows up to 10 seconds for graceful shutdown on SIGINT or SIGTERM. Run migrations before starting the service.
