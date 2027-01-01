#!/usr/bin/env bash
# Stops only what scripts/start-local.sh started. Databases are stopped, their data stays in the Docker volumes.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN="$ROOT/.local/run"

[[ -d "$RUN" ]] || { echo "Nothing to stop."; exit 0; }

# Field 22 of /proc/PID/stat, read after the process name because Next.js puts spaces in its name
start_time() { sed 's/.*) //' "/proc/$1/stat" 2>/dev/null | cut -d' ' -f20; }
# Same process as the one started, not a later one with the same number
running() { [[ "$(start_time "$1")" == "$2" ]]; }

failed=false
for name in frontend backend rag nutrition ml; do
  file="$RUN/$name.pid"
  [[ -f "$file" ]] || continue
  read -r pid started < "$file"
  if [[ -n "${started:-}" ]] && running "$pid" "$started"; then
    kill "$pid"
    for _ in $(seq 20); do running "$pid" "$started" || break; sleep 0.5; done
    running "$pid" "$started" && kill -9 "$pid"
    echo "$name: stopped"
  else
    echo "$name: was not running"
  fi
  rm -f "$file"
done

if [[ -f "$RUN/databases" ]]; then
  while read -r name; do
    if docker compose --project-directory "$ROOT" -f "$ROOT/docker-compose.yml" stop "$name" > /dev/null 2>&1; then
      echo "$name: stopped, data kept"
    else
      echo "$name: could not be stopped" >&2
      failed=true
    fi
  done < "$RUN/databases"
fi
$failed && exit 1
rm -rf "$RUN"
