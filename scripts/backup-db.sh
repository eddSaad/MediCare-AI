#!/usr/bin/env bash
# Saves the application database of the production stack in backups/, without stopping it.
#   scripts/backup-db.sh                     save, and keep the 14 most recent files
#   scripts/restore-db.sh backups/FILE.dump  matching restore
# The file holds personal and health data: copy it to another machine, encrypted.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."
export COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.prod.yml}" COMPOSE_ENV_FILES="${COMPOSE_ENV_FILES:-.env.prod}"
BACKUP_DIR="${BACKUP_DIR:-backups}"
KEEP="${KEEP:-14}"

umask 077
mkdir -p "$BACKUP_DIR"
file="$BACKUP_DIR/medicare-$(date -u +%Y%m%dT%H%M%SZ).dump"
trap 'rm -f "$file.part"' EXIT

docker compose exec -T postgres pg_dump -U medicare -Fc medicare > "$file.part"
# An incomplete file cannot be listed
docker compose exec -T postgres pg_restore --list < "$file.part" > /dev/null
mv "$file.part" "$file"
echo "Saved: $file ($(du -h "$file" | cut -f1))"

# Names sort by date
find "$BACKUP_DIR" -maxdepth 1 -name 'medicare-*Z.dump' | sort -r | tail -n "+$((KEEP + 1))" | while read -r old; do
  rm -- "$old"
  echo "Removed: $old"
done
