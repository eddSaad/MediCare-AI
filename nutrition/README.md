# MediCare AI Nutrition

Standalone FastAPI service. T02 exposes `GET /health`. The `mock` setting identifies the configured development mode. The provider implementation arrives in T06.

## Run locally with Windows PowerShell

Run these commands from `nutrition/`.

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements-dev.txt
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
.\.venv\Scripts\python.exe -m pytest -q
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8001 --reload
```

Copy `.env.example` only when `.env` is absent. In another terminal, run:

```powershell
(Invoke-WebRequest -UseBasicParsing http://127.0.0.1:8001/health).StatusCode
Invoke-RestMethod http://127.0.0.1:8001/health | ConvertTo-Json -Compress
```

Expect HTTP 200 and `{"status":"ok","version":"0.1.0","mode":"mock"}`. Swagger is at <http://127.0.0.1:8001/docs> in development.

## Data modes

Both modes are off by default. The service answers 503 until one is enabled.

| Setting | Effect |
| --- | --- |
| `SYNTHETIC_DEMO_ENABLED=true` | Accepts `data_mode: "synthetic"`, used by the tests and the demo endpoint. |
| `REAL_DATA_ENABLED=true` with `SYNTHETIC_DATA_ONLY=false` | Accepts `data_mode: "real"`, sent by Spring for a signed-in user. |

See the [contract](../docs/nutrition-contract.md) for the rules and for what Gemini receives.

## Run with Docker Desktop in Linux-container mode

Run from `nutrition/` after stopping the local Uvicorn instance.

```powershell
docker build -t medicare-nutrition:t02 .
docker run --rm -d --name medicare-nutrition-t02 -p 127.0.0.1:8001:8001 medicare-nutrition:t02
docker inspect --format '{{.State.Health.Status}}' medicare-nutrition-t02
Invoke-RestMethod http://127.0.0.1:8001/health | ConvertTo-Json -Compress
docker stop medicare-nutrition-t02
```

Repeat the inspect command if the status is `starting`. Expect `healthy` after the first successful probe.
