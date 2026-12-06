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

## Run locally

```bash
# 1. Backend — quick start with an H2 file database (no install needed)
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
#    or with PostgreSQL
docker compose up -d && cd backend && ./mvnw spring-boot:run

# 2. Frontend
cd frontend && npm install && npm run dev
```

Open http://localhost:3000. Default administrator: `admin@medicare.ma` / `Admin12345`.

To use the real model once it is deployed: `ML_MODE=remote ML_BASE_URL=http://localhost:8000`.

More details: [backend/README.md](backend/README.md), [frontend/README.md](frontend/README.md).

## Branches

- `chore/move-ml-project`: ML project moved to `ml/`
- `feature/backend`, `feature/frontend`: each side developed on its own
- `feature/integration`: both merged and checked together
