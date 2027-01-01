#!/usr/bin/env bash
# Puts a file of scripts/backup-db.sh back in the production database.
#   scripts/restore-db.sh backups/FILE.dump
# The file is loaded in a new database first. The current one is renamed, not deleted.
set -euo pipefail

[[ $# -eq 1 && -f "$1" ]] || { echo "Usage: $0 backups/FILE.dump" >&2; exit 2; }
dump="$(realpath "$1")"

cd "$(dirname "${BASH_SOURCE[0]}")/.."
export COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.prod.yml}" COMPOSE_ENV_FILES="${COMPOSE_ENV_FILES:-.env.prod}"
old="medicare_before_$(date -u +%Y%m%dt%H%M%S)"

sql() { docker compose exec -T postgres psql -U medicare -d postgres -v ON_ERROR_STOP=1 -q -c "$1"; }

sql "DROP DATABASE IF EXISTS medicare_restore"
sql "CREATE DATABASE medicare_restore"
if ! docker compose exec -T postgres pg_restore -U medicare -d medicare_restore --exit-on-error --single-transaction < "$dump"; then
  sql "DROP DATABASE medicare_restore"
  echo "The file could not be loaded. The current database was not changed." >&2
  exit 1
fi

echo "File loaded. Stopping the backend to switch the databases."
docker compose stop backend
sql "ALTER DATABASE medicare RENAME TO $old"
sql "ALTER DATABASE medicare_restore RENAME TO medicare"
docker compose up -d --no-deps --wait backend

echo "Restored. The previous database is kept as $old. When everything is checked, delete it with:"
echo "  docker compose exec postgres dropdb -U medicare $old"
