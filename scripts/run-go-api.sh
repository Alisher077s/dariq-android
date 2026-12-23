#!/bin/bash
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
export PATH="/usr/local/go/bin:/opt/homebrew/bin:$HOME/.docker/bin:$PATH"

if [[ ! -f "$root/.env.local" ]]; then
  echo "Missing .env.local. Configure DATABASE_URL, DARIQ_DB_PASSWORD and DARIQ_PROFILE_KEY as described in backend/README.md." >&2
  exit 1
fi
set -a
source "$root/.env.local"
set +a
: "${DATABASE_URL:?Missing DATABASE_URL}" "${DARIQ_DB_PASSWORD:?Missing DARIQ_DB_PASSWORD}" "${DARIQ_PROFILE_KEY:?Missing DARIQ_PROFILE_KEY}"

if ! docker info >/dev/null 2>&1; then
  echo "Start Docker Desktop, then run this task again." >&2
  exit 1
fi
cd "$root"
docker compose --env-file .env.local -p dariq-phone-dev -f backend/compose.yml up -d --wait
mkdir -p "$root/.gradle"
cd "$root/backend"
go run ./cmd/migrate
go build -o "$root/.gradle/dariq-ide-api" ./cmd/api

# Replace only the background instance previously started for this Mac.
pidfile="$root/.gradle/dariq-phone-api.pid"
if [[ -f "$pidfile" ]]; then
  pid="$(cat "$pidfile")"
  if [[ "$pid" =~ ^[0-9]+$ ]] && [[ "$(ps -p "$pid" -o command= 2>/dev/null || true)" == "$root/.gradle/dariq-phone-api" ]]; then
    echo "Stopping the previous DariQ background API."
    kill -TERM "$pid"
    for _ in {1..50}; do
      if ! /usr/sbin/lsof -nP -iTCP:8080 -sTCP:LISTEN >/dev/null 2>&1; then break; fi
      sleep 0.1
    done
  fi
  rm -f "$pidfile"
fi
if /usr/sbin/lsof -nP -iTCP:8080 -sTCP:LISTEN >/dev/null 2>&1; then
  echo "Port 8080 is already in use. Stop the other API instance first." >&2
  exit 1
fi
echo "Starting DariQ Go API on 127.0.0.1:8080."
exec "$root/.gradle/dariq-ide-api"
