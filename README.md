# MediCare AI

Diabetes risk assessment platform.

| Folder | Stack | Owner |
|---|---|---|
| `ml/` | FastAPI, NHANES pipeline, prediction model | ML team (do not edit from the platform side) |
| `backend/` | Spring Boot 3, Java 21 | Platform |
| `frontend/` | Next.js, TypeScript, Tailwind | Platform |

The backend talks to the ML service only through the prediction contract (`POST /predict`).
