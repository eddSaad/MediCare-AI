# MediCare AI — Backend

Spring Boot 4 (Java 21) REST API for the platform. It stores users, profiles, health records, lab tests and
risk assessments, and calls the ML model service through its prediction contract.

## Structure

```
com.medicare.backend
├── config        security (JWT), properties, first admin creation
├── controller    REST endpoints (thin: validate, delegate)
├── dto           request / response records, grouped by feature
├── entity        JPA entities + enums
├── exception     ApiException, ValidationException, global error handler
├── prediction    client for the ML model service (static placeholder or remote)
├── repository    Spring Data repositories
├── security      token issuing, current user
└── service       interfaces (facade) + impl/
```

## Run

```bash
# Local, no database to install (H2 file in ./data)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# With PostgreSQL: docker compose up -d postgres (repo root), then
./mvnw spring-boot:run

# Tests
./mvnw test
```

A first administrator is created at startup: `admin@medicare.ma` / `Admin12345` (override with `ADMIN_EMAIL`, `ADMIN_PASSWORD`).

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/medicare`, `medicare`, `medicare` | PostgreSQL connection |
| `JWT_SECRET` | dev value | HS256 key, 32+ characters |
| `CORS_ORIGINS` | `http://localhost:3000` | Frontend origin |
| `ML_MODE` | `static` | `static` = placeholder answering 0.0, `remote` = call the model service (default in Docker Compose) |
| `ML_BASE_URL` | `http://localhost:8000` | Model service URL (`POST /api/v1/predictions/diabetes`) |

## Endpoints

All endpoints except `/api/auth/**` need `Authorization: Bearer <token>`.

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login` | Create account / sign in, returns a token |
| POST | `/api/auth/forgot-password` | Reset request (logged only, no mail server yet) |
| GET, DELETE | `/api/account` | Current account / delete it |
| PUT | `/api/account/password` | Change password: returns a new token, every older token gets 401 |
| GET, PUT | `/api/profile` | "Complete your profile" data, with completion % |
| GET | `/api/assessments/prefill` | Form values from profile, last health record and latest lab tests |
| POST, GET | `/api/assessments` | Run an assessment / list them |
| GET | `/api/assessments/{id}` | One assessment with its health record |
| GET | `/api/health-records`, `/api/health-records/{id}` | Measurement history |
| GET, POST, PUT, DELETE | `/api/lab-tests[/{id}]` | Lab tests (HbA1c, fasting glucose) |
| POST | `/api/chat` | Question about diabetes, answered from the guide by the RAG service |
| GET | `/api/admin/users`, `/api/admin/users/{id}`, `/api/admin/stats` | Admin: search users, detail, figures |
| PATCH | `/api/admin/users/{id}/status`, `/api/admin/users/{id}/role` | Admin: enable/disable, change role |

Errors use the same shape as the model service:
`{"error": {"code": "validation_error", "message": "...", "details": [{"field", "rule", "message"}]}}`.

## Model service

`POST /api/assessments` validates the 18 inputs (including the smoking / activity skip patterns), saves a health
record, and sends the contract body to the model service. Fields that do not apply are omitted, as the contract
requires. With `ML_MODE=static` the answer is always `probability 0.0`, model `static`, version `preview`, and the
response has `preview: true`.
