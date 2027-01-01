#!/usr/bin/env bash
# Starts the whole application on this computer, one service after the other.
# PostgreSQL and pgvector run in Docker, the other services run directly (less memory and disk).
#   scripts/start-local.sh             without the assistant
#   scripts/start-local.sh --with-rag  with the assistant (Gemini key in RAG/.env, about 1.4 GB of memory)
# Logs: .local/logs    Stop: scripts/stop-local.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUN="$ROOT/.local/run"
LOGS="$ROOT/.local/logs"
ML_PYTHON="${ML_PYTHON:-$ROOT/medicareai/bin/python}"
RAG_PYTHON="${RAG_PYTHON:-$ROOT/RAG/RAG/bin/python}"
WITH_RAG=false

case "${1:-}" in
  "") ;;
  --with-rag) WITH_RAG=true ;;
  *) echo "Usage: $0 [--with-rag]" >&2; exit 2 ;;
esac

say() { printf '%s\n' "$*"; }
fail() { say "ERROR: $*" >&2; exit 1; }

[[ -e "$RUN" ]] && fail "Already started. Run scripts/stop-local.sh first."

# Same settings as Docker Compose. Lines are read as text and never shown.
if [[ -f "$ROOT/.env" ]]; then
  while IFS= read -r line || [[ -n "$line" ]]; do
    line="${line%$'\r'}"
    [[ "$line" =~ ^[A-Za-z_][A-Za-z0-9_]*= ]] || continue
    key="${line%%=*}"
    value="${line#*=}"
    if [[ "$value" =~ ^\"(.*)\"$ || "$value" =~ ^\'(.*)\'$ ]]; then value="${BASH_REMATCH[1]}"; fi
    [[ -v "$key" ]] || export "$key=$value"
  done < "$ROOT/.env"
fi
BACKEND_PORT="${BACKEND_PORT:-8080}"
FRONTEND_PORT="${FRONTEND_PORT:-3000}"

port_busy() { (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null; }

[[ -x "$ML_PYTHON" ]] || fail "Python environment not found: $ML_PYTHON (set ML_PYTHON)"
[[ -d "$ROOT/frontend/node_modules" ]] || fail "Run 'npm ci' in frontend/ first."
PORTS=(8000 8001 "$BACKEND_PORT" "$FRONTEND_PORT")
if $WITH_RAG; then
  [[ -x "$RAG_PYTHON" ]] || fail "Python environment not found: $RAG_PYTHON (set RAG_PYTHON)"
  PORTS+=(8002)
fi
for port in "${PORTS[@]}"; do
  port_busy "$port" && fail "Port $port is already used by another program."
done

mkdir -p "$RUN" "$LOGS"
# On any failure or Ctrl+C, stop what was already started
on_exit() {
  local code=$?
  [[ $code -eq 0 ]] && return
  say "Start failed: stopping what was started. Logs: .local/logs" >&2
  "$ROOT/scripts/stop-local.sh" >&2
}
trap on_exit EXIT
trap 'exit 130' INT TERM

compose() { docker compose --project-directory "$ROOT" -f "$ROOT/docker-compose.yml" "$@"; }

start_database() {
  local name=$1
  if [[ -n "$(compose ps -q --status running "$name")" ]]; then
    say "$name: already running, it will be left running"
    return
  fi
  say "$name: starting"
  echo "$name" >> "$RUN/databases"
  compose up -d --no-build --pull never --wait --wait-timeout 120 "$name" > "$LOGS/$name.log" 2>&1
}

# Field 22 of /proc/PID/stat, read after the process name because Next.js puts spaces in its name
start_time() { sed 's/.*) //' "/proc/$1/stat" | cut -d' ' -f20; }

# start NAME FOLDER URL EXPECTED_STATUS COMMAND...
start() {
  local name=$1 folder=$2 url=$3 expected=$4 pid
  shift 4
  say "$name: starting"
  (cd "$folder" && exec setsid "$@") > "$LOGS/$name.log" 2>&1 < /dev/null &
  pid=$!
  # The start time tells this process from a later one that gets the same number
  echo "$pid $(start_time "$pid")" > "$RUN/$name.pid"
  for _ in $(seq 120); do
    if [[ "$(curl -s -o /dev/null -m 2 -w '%{http_code}' "$url" || true)" == "$expected" ]]; then
      say "$name: ready"
      return
    fi
    kill -0 "$pid" 2>/dev/null || { say "$name stopped. See .local/logs/$name.log" >&2; return 1; }
    sleep 1
  done
  say "$name did not answer in time. See .local/logs/$name.log" >&2
  return 1
}

# True when OUTPUT is missing or older than one of the sources
outdated() {
  local output=$1
  shift
  [[ ! -e "$output" || -n "$(find "$@" -newer "$output" -print -quit)" ]]
}

start_database postgres
start_database pgvector

start ml "$ROOT/ml" http://127.0.0.1:8000/health 200 \
  env MODEL_PATH="$ROOT/models/diabetes_risk_model.joblib" \
  "$ML_PYTHON" -m uvicorn app.main:app --host 127.0.0.1 --port 8000

# Mock provider: no Gemini key needed, and the UI says that the plan is a demo
start nutrition "$ROOT/nutrition" http://127.0.0.1:8001/health 200 \
  env LLM_PROVIDER=mock SYNTHETIC_DATA_ONLY=false REAL_DATA_ENABLED=true \
  "$ML_PYTHON" -m uvicorn app.main:app --host 127.0.0.1 --port 8001

if $WITH_RAG; then
  start rag "$ROOT/RAG" http://127.0.0.1:8002/health 200 \
    env CUDA_VISIBLE_DEVICES= "$RAG_PYTHON" -m uvicorn rag.api:app --host 127.0.0.1 --port 8002
fi

JAR="$ROOT/backend/target/backend-0.0.1-SNAPSHOT.jar"
if outdated "$JAR" "$ROOT/backend/src/main" "$ROOT/backend/pom.xml"; then
  say "backend: building"
  (cd "$ROOT/backend" && MAVEN_OPTS=-Xmx384m sh ./mvnw -B -ntp -q -DskipTests package) > "$LOGS/backend-build.log" 2>&1
  touch "$JAR"  # Maven keeps the old date when nothing changed
fi
start backend "$ROOT/backend" "http://127.0.0.1:$BACKEND_PORT/api/account" 401 \
  env DB_URL="jdbc:postgresql://127.0.0.1:${POSTGRES_PORT:-5432}/medicare" DB_USER=medicare DB_PASSWORD="${DB_PASSWORD:-medicare}" \
  PORT="$BACKEND_PORT" CORS_ORIGINS="http://localhost:$FRONTEND_PORT" \
  ML_MODE=remote ML_BASE_URL=http://127.0.0.1:8000 \
  NUTRITION_ENABLED=true NUTRITION_BASE_URL=http://127.0.0.1:8001 RAG_BASE_URL=http://127.0.0.1:8002 \
  java -Xmx512m -jar "$JAR"

# The backend address is written in the browser code at build time
STANDALONE="$ROOT/frontend/.next/standalone"
API_URL="http://localhost:$BACKEND_PORT"
STAMP="$ROOT/frontend/.next/local-api-url"
if outdated "$STAMP" "$ROOT/frontend/src" "$ROOT/frontend/package-lock.json" "$ROOT/frontend/next.config.ts" \
    || [[ "$(cat "$STAMP")" != "$API_URL" ]]; then
  say "frontend: building"
  (cd "$ROOT/frontend" && NEXT_TELEMETRY_DISABLED=1 NEXT_PUBLIC_API_URL="$API_URL" npm run build) > "$LOGS/frontend-build.log" 2>&1
  rm -rf "$STANDALONE/.next/static"
  cp -r "$ROOT/frontend/.next/static" "$STANDALONE/.next/static"
  echo "$API_URL" > "$STAMP"
fi
start frontend "$STANDALONE" "http://127.0.0.1:$FRONTEND_PORT/login" 200 \
  env NODE_ENV=production PORT="$FRONTEND_PORT" HOSTNAME=127.0.0.1 node server.js

say ""
say "Ready: http://localhost:$FRONTEND_PORT   (stop with scripts/stop-local.sh)"
if $WITH_RAG; then
  say "If the assistant finds nothing, load the guide once: cd RAG && RAG/bin/python -m scripts.ingest"
else
  say "The assistant is off. Start with --with-rag to use it."
fi
