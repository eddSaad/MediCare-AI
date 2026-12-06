# MediCare AI

Diabetes risk assessment platform for adults in Morocco.

| Folder | Stack | Owner |
|---|---|---|
| `ml/` | FastAPI, NHANES pipeline, prediction model | ML team (not edited from the platform side) |
| `backend/` | Spring Boot 4, Java 21, PostgreSQL | Platform |
| `frontend/` | Next.js 16, TypeScript | Platform |

```
frontend (Next.js :3000) ──REST + JWT──▶ backend (Spring Boot :8080) ──POST /predict──▶ ml model service (FastAPI :8000)
                                               │
                                               └── PostgreSQL :5432
```

The backend talks to the model service only through the prediction contract. Until the model is deployed it runs with
`ML_MODE=static`: every assessment answers probability 0.0 (model `static`, version `preview`) and the UI shows a
"Modèle en aperçu" notice.

## Run with Docker (recommended)

```bash
docker compose up --build
```

This starts PostgreSQL, the backend (http://localhost:8080) and the frontend (http://localhost:3000).
Default administrator: `admin@medicare.ma` / `Admin12345`. To change secrets or settings, copy `.env.example` to `.env`.

- Data is kept in the `postgres-data` volume (`docker compose down -v` removes it).
- To use the real model once the ML service runs on the host: set `ML_MODE=remote` in `.env`
  (`ML_BASE_URL` defaults to `http://host.docker.internal:8000`).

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
