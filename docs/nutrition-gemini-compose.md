# Gemini in the local Docker Compose demo

The opt-in `docker-compose.gemini.yml` override starts the Gemini
demo with PostgreSQL, Spring Boot and Next.js. It attaches only Nutrition to
a dedicated outbound bridge while keeping its internal Spring connection and
leaving port 8001 unpublished. Only Nutrition receives the Compose secret
mounted at `/run/secrets/llm_api_key`. Pydantic reads that file when present.
The bridge provides the outbound route for the local demo. AWS destination
filtering is a separate deployment task. See
[Compose networks](https://docs.docker.com/reference/compose-file/networks/)
and [Compose secrets](https://docs.docker.com/reference/compose-file/secrets/).

Plans use the saved profile of the signed-in user. Gemini receives no health
data, but the allowed-food list can hint at an allergy. See
[What Gemini receives](nutrition-contract.md#what-gemini-receives).

## Start the demo on Windows

Use Docker Desktop with Linux containers and Compose v2.33.1 or later
for `gw_priority`. Run these commands from the repository root in cmd.exe.
The separate project name and ports allow the earlier release-review
project to keep its own containers and database.

```bat
docker compose version
set "FRONTEND_PORT=23001"
set "BACKEND_PORT=28081"
set "POSTGRES_PORT=25433"
set "ML_MODE=remote"
set "LLM_MODEL=gemini-3.5-flash-lite"
docker compose -p medicare-gemini -f docker-compose.yml -f docker-compose.gemini.yml config -q
```

After the configuration check passes, use the Python virtual environment in
`nutrition/.venv` to start the stack:

```bat
.\nutrition\.venv\Scripts\python.exe -c "import getpass, os, subprocess; env = dict(os.environ, MEDICARE_GEMINI_API_KEY=getpass.getpass('Paste the verified Gemini API key: ').strip()); raise SystemExit(subprocess.call(['docker','compose','-p','medicare-gemini','-f','docker-compose.yml','-f','docker-compose.gemini.yml','up','--build','--wait','--wait-timeout','300'], env=env))"
```

Paste the same key that passed the Windows probe at the hidden prompt. The
Python launcher supplies it to the Compose subprocess, and Nutrition reads
it from the mounted secret file. Use the same Gemini model as in the Windows
probe.

## Verify the running stack

Use the same cmd.exe session for the project configuration. The Compose
override mounts the runner and its synthetic fixture read-only for local
acceptance. Run against port 8001 inside the Nutrition container.

```bat
docker compose -p medicare-gemini -f docker-compose.yml -f docker-compose.gemini.yml ps
docker exec medicare-gemini-nutrition-1 python -m tools.run_acceptance --provider gemini --target docker --port 8001 > "%TEMP%\medicare-gemini-docker-acceptance.json"
echo %ERRORLEVEL%
type "%TEMP%\medicare-gemini-docker-acceptance.json"
```

Expect a healthy stack, no host mapping for Nutrition, exit code `0` and
five passing checks. Then open `http://localhost:23001`, register a synthetic
account in the new Compose project, create a synthetic assessment and
generate a one-day Nutrition plan. Verify HTTP `201` from Spring and Gemini
provenance, then reopen the stored plan from history. The runner exercises
FastAPI and the browser smoke test verifies Spring, Next.js and persistence.

## Recover the two observed startup failures

If Compose reports Spring as unhealthy during a slow startup, check its logs
and current health. When Spring has become healthy and the frontend is
still in the Created state, start the existing frontend container.

```bat
docker logs --tail 80 medicare-gemini-backend-1
docker inspect --format "{{.State.Health.Status}}" medicare-gemini-backend-1
curl.exe -i http://127.0.0.1:28081/api/account
docker start medicare-gemini-frontend-1
```

A `401` from the unauthenticated account endpoint is expected. Once the
frontend is healthy, use the browser check above.

If the runner reports `503 nutrition_unavailable` and the Nutrition logs
show `HTTP 400` from Gemini, compare the mounted key with the key that passed
the Windows probe. The command passes the submitted key over standard input
and prints only `True` or `False`.

```bat
.\nutrition\.venv\Scripts\python.exe -c "import getpass, subprocess; key = getpass.getpass('Paste the verified Gemini API key: ').strip(); subprocess.run(['docker','exec','-i','medicare-gemini-nutrition-1','python','-c','import hmac, sys; from app.config import Settings; print(hmac.compare_digest(sys.stdin.buffer.read(), Settings().llm_api_key.get_secret_value().encode()))'], input=key.encode(), check=True)"
```

If the comparison reports `False`, recreate only Nutrition with the verified
key. This cleared the HTTP 400 during the rehearsal and reused the existing
image.

```bat
.\nutrition\.venv\Scripts\python.exe -c "import getpass, os, subprocess; env = dict(os.environ, MEDICARE_GEMINI_API_KEY=getpass.getpass('Paste the verified Gemini API key: ').strip()); raise SystemExit(subprocess.call(['docker','compose','-p','medicare-gemini','-f','docker-compose.yml','-f','docker-compose.gemini.yml','up','-d','--no-deps','--force-recreate','--wait','nutrition'], env=env))"
```

## Stop the demo

Run this from the repository root:

```bat
docker compose -p medicare-gemini -f docker-compose.yml -f docker-compose.gemini.yml stop
```

The AWS follow-up will use a deployment-specific secret source and network
configuration. See [progress.md](progress.md) for the Windows and Docker
acceptance evidence.
