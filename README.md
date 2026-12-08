# MediCare AI

Diabetes risk assessment platform for adults in Morocco.

| Folder | Stack | Owner |
|---|---|---|
| `ml/` | FastAPI, NHANES pipeline, prediction model | ML team (not edited from the platform side) |
| `backend/` | Spring Boot 4, Java 21, PostgreSQL | Platform |
| `frontend/` | Next.js 16, TypeScript | Platform |
| `nutrition/` | FastAPI, synthetic meal plans and general advice | Nutrition |

```mermaid
flowchart TD
  front["Next.js"] -->|REST and JWT| backend["Spring Boot"]
  backend --> db["PostgreSQL"]
  backend -->|Private Docker network| nutrition["FastAPI Nutrition"]
  backend -.->|Optional remote prediction| ml["ML service"]
```

The backend talks to the model service only through the prediction contract. Until the model is deployed it runs with
`ML_MODE=static`: every assessment answers probability 0.0 (model `static`, version `preview`) and the UI shows a
"Modèle en aperçu" notice.

## Run with Docker (recommended)

```bash
docker compose up --build
```

This starts PostgreSQL, the [backend](http://localhost:8080), the [frontend](http://localhost:3000) and the private Nutrition service. Only the local host can reach the published ports.
Default administrator: `admin@medicare.ma` / `Admin12345`. To change secrets or settings, copy `.env.example` to `.env`.

- PostgreSQL data stays in the project’s `postgres-data` volume. `docker compose down` stops the stack and preserves that volume.
- To use the real model once the ML service runs on the host: set `ML_MODE=remote` in `.env`
  (`ML_BASE_URL` defaults to `http://host.docker.internal:8000`).

### Nutrition demo

Set `NUTRITION_ENABLED=true` in the project’s ignored `.env` or in the shell running Compose. This enables generation in Spring and in FastAPI. The container uses the mock provider and accepts synthetic data only. Spring reaches Nutrition at `http://nutrition:8001` on a dedicated internal network, with no host port published for Nutrition.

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

Open the [Nutrition page](http://localhost:13000/nutrition). Register a synthetic test account for this Compose project, save a Nutrition profile, and create a synthetic assessment. Generate a seven-day program and check that it appears in history. Delete it and confirm it disappears. Then generate general advice and confirm that the history remains unchanged.

The PostgreSQL probe uses TCP so the final server must accept connections. Spring waits for both PostgreSQL and Nutrition. Next.js waits for the Spring HTTP probe, which expects a 401 from Spring Security on the authenticated account route. The local stack still uses Hibernate schema updates. For a migration-managed PostgreSQL deployment, run the versioned scripts under `backend/db/migrations/` using the team's migration process.

If startup fails, run `docker compose -p medicare-t16 ps -a` and `docker compose -p medicare-t16 logs --tail=80 postgres nutrition backend frontend`. Stop the stack with `docker compose -p medicare-t16 down`. Changing the backend host port requires rebuilding the frontend because the public API URL is compiled into the browser bundle.

For the reviewer workflow and evidence, see the [Nutrition demo guide](docs/nutrition-demo.md) and [platform acceptance](docs/nutrition-platform-acceptance.md).

## Run without Docker (development)

```bash
# Backend with an H2 file database (no install needed)
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Frontend
cd frontend && npm install && npm run dev
```

More details: [backend/README.md](backend/README.md), [frontend/README.md](frontend/README.md).

## Branches

- `chore/move-ml-project`: ML project moved to `ml/`
- `feature/backend`, `feature/frontend`: each side developed on its own
- `feature/integration`: both merged and checked together
- `feature/docker`: whole platform with `docker compose`
