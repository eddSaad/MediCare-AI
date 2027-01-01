# MediCare AI

Diabetes risk assessment platform for adults in Morocco.

| Folder | Stack | Owner |
|---|---|---|
| `ml/` | FastAPI, NHANES pipeline, prediction model | ML team |
| `backend/` | Spring Boot 4, Java 21, PostgreSQL | Platform |
| `frontend/` | Next.js 16, TypeScript | Platform |
| `nutrition/` | FastAPI, educational meal suggestions and general advice | Nutrition |
| `RAG/` | FastAPI, pgvector, answers from the diabetes guide | RAG |

```mermaid
flowchart TD
  front["Next.js"] -->|REST and JWT| backend["Spring Boot"]
  backend --> db["PostgreSQL"]
  backend -->|Private Docker network| nutrition["FastAPI Nutrition"]
  backend -->|Private Docker network| ml["FastAPI ML"]
  backend -->|Question only| rag["FastAPI RAG"]
  rag --> vectors["pgvector"]
  rag -->|Question and guide excerpts| gemini["Gemini"]
```

The backend talks to the model service only through the prediction contract. With Docker it runs with
`ML_MODE=remote` and calls the private `ml` service, which reads `models/diabetes_risk_model.joblib`. If that service is
down or has no model, the assessment fails with a clear error and nothing is saved.

Outside Docker the default stays `ML_MODE=static`: every assessment answers 0.0 (model `static`, version `preview`) and
the UI shows a "Modèle en aperçu" notice.

The result is a risk score, not a probability of having diabetes and not a diagnosis: the model was trained with balanced
classes and is not calibrated. It does not use HbA1c or fasting glucose, so values in the diabetes range (HbA1c ≥ 6.5 %,
fasting glucose ≥ 126 mg/dL) show a separate message.

## Run with Docker (recommended)

```bash
docker compose up --build
```

This starts PostgreSQL, the [backend](http://localhost:8080), the [frontend](http://localhost:3000) and the private ML and Nutrition services. Only the local host can reach the published ports.
Default administrator: `admin@medicare.ma` / `Admin12345`. To change secrets or settings, copy `.env.example` to `.env`.

- PostgreSQL data stays in the project’s `postgres-data` volume. `docker compose down` stops the stack and preserves that volume.
- To call an ML service running on the host instead, set `ML_BASE_URL=http://host.docker.internal:8000` in `.env`.
  An older `.env` that sets `ML_MODE=static` keeps the placeholder.

### Nutrition demo

Nutrition is on by default. Set `NUTRITION_ENABLED=false` in the project’s ignored `.env` to turn it off. Plans use the saved nutrition profile, the chosen assessment and its health record. They are an educational suggestion, not a medical diet. Without a Gemini key, the mock provider assembles the meals and the UI says the plan is a demo. Spring reaches Nutrition at `http://nutrition:8001` on a dedicated internal network, with no host port published for Nutrition.

To run beside development services on Windows, use these commands from the repository root in `cmd.exe`.

```cmd
set "NUTRITION_ENABLED=true"
set "FRONTEND_PORT=13000"
set "BACKEND_PORT=18080"
set "POSTGRES_PORT=15432"
docker compose -p medicare-t16 config --quiet
docker compose -p medicare-t16 up --build --wait --wait-timeout 600
docker compose -p medicare-t16 ps
```

Open the [Nutrition page](http://localhost:13000/nutrition). Register a synthetic test account for this Compose project, save a Nutrition profile, and create a synthetic assessment with `ML_MODE=remote` (a static result gives general advice only). Generate a seven-day program and check that it appears in history. Delete it and confirm it disappears. Then generate general advice and confirm that the history remains unchanged.

The PostgreSQL probe uses TCP so the final server must accept connections. Spring waits for both PostgreSQL and Nutrition. Next.js waits for the Spring HTTP probe, which expects a 401 from Spring Security on the authenticated account route. Flyway creates and updates the PostgreSQL tables when the backend starts. A database from before Flyway needs one manual step: see [the database guide](docs/database.md).

If startup fails, run `docker compose -p medicare-t16 ps -a` and `docker compose -p medicare-t16 logs --tail=80 postgres nutrition backend frontend`. Stop the stack with `docker compose -p medicare-t16 down`. Changing the backend host port requires rebuilding the frontend because the public API URL is compiled into the browser bundle.

For the reviewer workflow and evidence, see the [Nutrition demo guide](docs/nutrition-demo.md) and [platform acceptance](docs/nutrition-platform-acceptance.md).

### Assistant (RAG)

The Assistant page answers questions about diabetes from the guide and shows the pages used (page numbers of the PDF file). It is opt-in because it needs a Gemini key. Without it, the rest of the platform works and the page says the assistant is unavailable.

1. Put the PDF in `RAG/doc/`. It stays out of Git and out of the image, and is mounted read-only.
2. Set `MEDICARE_GEMINI_API_KEY` in the shell. Compose passes it as a secret file.
3. Load the guide once, then start the stack:

```bash
docker compose --profile rag run --rm rag python -m scripts.ingest
docker compose --profile rag up --build
```

- Only the question is sent to the RAG service: no identity and no health record. Questions are not saved or logged. Gemini receives the question and 6 excerpts of the guide.
- Each user can ask 10 questions per 10 minutes (`RAG_MAX_QUESTIONS`). The count is in memory, for one backend instance.
- The `rag` service has no published port. Its outbound network is meant for Gemini, but Compose cannot restrict the destination.

## Put it on a server

GitHub Actions tests the project and builds the images. `docker-compose.prod.yml` runs them on one Linux server, behind HTTPS. See the [deployment guide](docs/deployment.md).

## Start everything on one computer

```bash
scripts/start-local.sh              # add --with-rag for the assistant
scripts/stop-local.sh
```

PostgreSQL and pgvector run in Docker. The other services run directly, which needs less memory and disk than the full Docker stack. The script waits for each service, and stops what it started if one fails. Logs are in `.local/logs`. Stopping keeps the data.

It needs the `postgres:17` and `pgvector/pgvector:pg17` images, Java 21, Node 22 or later with `npm ci` done in `frontend/`, and a Python environment with the packages of `ml/requirements-api.txt` plus `pydantic-settings` (`medicareai/`, or set `ML_PYTHON`). The assistant also needs `RAG/requirements.txt` (`RAG/RAG/`, or set `RAG_PYTHON`).

Tests: `cd backend && ./mvnw test`, `cd frontend && npm test`.

## Run without Docker (development)

```bash
# Backend with an H2 file database (no install needed)
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Frontend
cd frontend && npm install && npm run dev

# ML API on port 8000 (then start the backend with ML_MODE=remote)
cd ml && pip install -r requirements.txt && uvicorn app.main:app --port 8000

# RAG API on port 8002, with the Gemini key in RAG/.env (the guide is loaded once)
docker compose up -d pgvector
cd RAG && pip install -r requirements-dev.txt
python -m scripts.ingest && uvicorn rag.api:app --port 8002

# RAG tests, without Gemini or the PDF, then the retrieval score
cd RAG && python -m pytest
cd RAG && python -m scripts.eval_db

# ML tests, without AWS
cd ml && python -m pytest app/services/tests

# NHANES data pipeline, only when the data must be rebuilt (needs AWS credentials)
cd ml && python -m app.services.processing.run
```

More details: [backend/README.md](backend/README.md), [frontend/README.md](frontend/README.md).

## Branches

- `chore/move-ml-project`: ML project moved to `ml/`
- `feature/backend`, `feature/frontend`: each side developed on its own
- `feature/integration`: both merged and checked together
- `feature/docker`: whole platform with `docker compose`
