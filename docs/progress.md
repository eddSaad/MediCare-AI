# MediCare AI Nutrition progress

## 2026-12-07

| Item | State |
| --- | --- |
| Specification | Nutrition cahier des charges V1.0, §§24–26 for T10 |
| Active milestone | M4 · T12 — Typed Spring-to-Nutrition client ready for Windows verification. Assessment ownership and public endpoint wiring follow in the next batch. |
| GitHub snapshot at T02 kickoff | `main`: `b4035ce5eb390f7b2d6a03a3305db1839cccb75c`. `feature/integration`: `979eb01f255bc53840d3001eb72bebdb5e2149a9`. Integration was 9 commits ahead and 2 behind. |
| T01 · M0 | Specification reread, repo state audited, decision and progress logs prepared for user review and versioning. |
| T02 · M1 | Acceptance checks passed on the Windows workstation and in Docker Desktop. Local commit `7e7e5b6` on `local/nutrition-t02`. |
| T03 · M1 | Acceptance checks passed on Windows. Local commit `35f817e` on `local/nutrition-t02`. |
| T04 · M1 | 80 tests passed on Windows. Local commit `d8eb589` on `local/nutrition-t02`. |
| T05 · M2 | 125 tests passed on Windows. Local commit `d30dfc1` on `local/nutrition-t02`. |
| T06 · M2 | 146 tests passed on Windows and the live synthetic mock smoke test passed. Local commit `2311a2e` on `local/nutrition-t02`. |
| T07 · M2 | Windows and live synthetic Gemini checks passed. Local commit `be594ad` on `local/nutrition-t02`. |
| T08 · M3 | 174 tests passed on Windows. Local commit `c493845` on `local/nutrition-t02`. |
| T09 · M3 | Local commit `cecbe38` on `local/nutrition-t02`. The full 184-test Windows suite was reconfirmed in T10. |
| T10 · M3 | Standalone acceptance complete at local commit `85ba519`. Upstream PR #1 head `1da8cd5` merged into `feature/integration` at `74964e0`. |
| T11 · M4 | Integration working base verified at `74964e0`. The separate platform-to-main merge remains pending. |

### Implementation and evidence

- `nutrition/app/{__init__.py,config.py,main.py}` contains FastAPI bootstrap, validated settings and typed `GET /health`. Mock is the configured mode. The mock provider itself is scheduled for T06.
- `nutrition/requirements.txt` and `requirements-dev.txt` pin direct dependencies. `.env.example`, `.gitignore` and `.dockerignore` cover local configuration and build exclusions.
- `nutrition/Dockerfile` defines the standalone Python 3.11 image and health check. `nutrition/tests/test_api.py` and `nutrition/README.md` cover tests and local startup. This journal and `docs/decisions.md` record progress and decisions.
- Reference run on 2026-12-07, Python 3.11.18, dependency consistency check passed. `python -m pytest -q -W error` passed all 5 cases. Uvicorn returned HTTP 200 with the expected health JSON in development and production. OpenAPI returned 200 in development and 404 in production.
- Windows workstation run, Python 3.11.9. `python -m pytest -q -W error` reported `5 passed in 9.95s`. A live Uvicorn process returned HTTP 200 with `{"status":"ok","version":"0.1.0","mode":"mock"}`.
- Docker Desktop 4.77.0, Linux engine 29.5.3. `docker build -t medicare-nutrition:t02 .` completed in 169.4 s. Container `medicare-nutrition-t02` reported `healthy` and returned the expected health JSON through the published loopback port.
- T03 request reference adds `nutrition/app/schemas/{__init__.py,request.py}`, `nutrition/tests/test_request_schema.py` and the §13 synthetic regression fixture at `nutrition/tests/fixtures/recommendation_request.json`.
- T03 request verification. The reference run on Python 3.11.18 passed 24 tests, including the 5 T02 checks, and verified JSON parsing and the generated request JSON Schema. Windows reported `24 passed in 6.99s` with warnings treated as errors.
- T03 request choices for review. Match the platform's age, height, weight and optional lab bounds. Check supplied BMI against the calculation within 0.1. Use 0–180 minutes for cooking time, 3–4 meals and stable code strings for catalogue fields. Preserve `unknown` screening answers for later eligibility. Treat `data_mode` as input to be checked against trusted runtime configuration once the endpoint is wired.
- T03 response reference adds `nutrition/app/schemas/response.py` and `nutrition/tests/test_response_schema.py`. The reference suite passed all 42 tests with warnings treated as errors. Windows also reported 42 passing tests.
- T03 response choices. `VALID` requires 1 or 7 consecutive days, three main meal slots and an optional snack with a consistent day-to-day meal count. P0 units are `g`, `ml` and `portion`. Nutrient values stay null until FR-11. `GENERAL_ONLY` and `REFERRED` carry empty plans. `advice` normally yields `GENERAL_ONLY` and can carry `REFERRED` when a safety rule calls for it, preserving SAF-05 priority. A later service validator compares the response against the request, catalogue and source context.

- T03 HTTP reference adds `nutrition/app/api/{__init__.py,routes.py}`, `nutrition/tests/test_recommend_api.py` and `docs/nutrition-contract.md`. It updates `nutrition/app/main.py` to register the router and validation handler. The reference suite passed 48 tests with warnings treated as errors. `/recommend` returns sanitized 422 errors for invalid input and an explicit 503 for well-formed requests until the engine is wired. The published OpenAPI declares the later 200 result variants and structured error responses.
- T03 workstation acceptance. The complete Windows suite passed all 48 tests under `python -m pytest -q -W error` after the router registration was applied to `app/main.py`.

- T04 reference adds a 20-ingredient P0 catalogue, three source-linked French general-advice cards, typed dataset loaders and 27 fixture variants covering P01–P20. The fixture manifest names expected future behavior, including provider and ownership cases. The current tests verify fixture contracts and catalogue/source consistency offline.
- T04 reference run on Python 3.11.18 passed all 80 tests with warnings treated as errors. Advice remains marked for professional review. Availability and budget tags are indicative, and halal candidate flags carry no certification. The T03 route still returns 503 for schema-valid requests.
- T04 workstation acceptance. Windows reported `80 passed in 3.34s` from `python -m pytest -q -W error`.

- T05 screening adds `nutrition/app/validators/{__init__.py,eligibility.py}` and `nutrition/tests/test_eligibility.py`. The offline function returns `SCREENING_PASSED`, `GENERAL_ONLY`, `REFERRED` or `CLARIFICATION_REQUIRED` with stable reason codes. Symptom referral takes priority over other medical flags, then advice or clarification, then assessment usability. Passing screening only permits catalogue checks.
- T05 screening policy. Preview and static results are ignored. A usable assessment requires a date, risk label, compatible provenance and a trusted freshness limit. The project does not define that limit, so generation remains blocked if configuration does not supply one. Seven days is a fixture-only test setting. Synthetic assessments require a trusted demo flag as well as a synthetic request. The referral copy is static and refers to local emergency services conditionally. [General emergency guidance](https://www.nhs.uk/nhs-services/urgent-and-emergency-care-services/when-to-call-999/)
- T05 screening reference run on Python 3.11.18 passed 104 tests with warnings treated as errors. Windows also reported 104 passing tests. The HTTP endpoint remains on its T03 contract stub until the pipeline is wired.
- T05 catalogue batch adds `nutrition/app/validators/constraints.py` and `nutrition/tests/test_constraints.py`. It intersects known allergy exclusions with supported dietary restrictions, resolves exact normalized catalogue references and fails closed on ambiguous or unsupported declarations and empty candidate lists. Supported restrictions are HALAL, VEGETARIAN and VEGAN. Unknown disliked-food references require clarification. Low-budget preferences only reorder eligible foods.
- The ingredient lookup verifies stable candidate IDs and permitted units for T06. It returns the catalogue entry for the server to supply the canonical label. FDA taxonomy limitations, product-level verification, cross-contact and final response validation remain governed by the knowledge and safety notes. The full T05 reference suite passed 125 tests with warnings treated as errors.

- T06 adds the provider protocol, offline mock, recommendation service and draft validator. It wires them into the existing HTTP route, extends trusted demo settings, and updates `docs/nutrition-contract.md` with the smoke test. The provider receives only eligible food IDs, units and schedule dimensions. The server supplies labels and source metadata. General advice and referral bypass the provider.
- T06 choices. The synthetic demo defaults off. Enabling it requires `SYNTHETIC_DEMO_ENABLED=true` and `SYNTHETIC_DATA_ONLY=true`. Requests marked `real` are rejected. The mock uses a seven-day freshness limit for synthetic assessments only, a single provider attempt and a configurable timeout. Invalid output returns 502, provider unavailability returns 503 and timeout returns 504. No partial plan is returned. Advice still awaits professional review and the demo uses no external API.
- T06 reference run on Python 3.11.18 passed 146 tests with warnings treated as errors. Live Uvicorn also returned health 200 and `POST /recommend` 200 with `VALID`, provider `mock` and seven days for the synthetic fixture.
- T06 workstation HTTP acceptance. Windows Uvicorn logged `POST /api/v1/nutrition/recommend` HTTP 200. PowerShell reported `VALID`, `mock` and `7` days. Windows also reported `146 passed in 3.58s`. The disabled-route tests now set the demo flag explicitly, and the reference suite still passes all 146 cases even when the shell enables the demo.

- T07 adds `nutrition/app/providers/gemini.py`, `nutrition/tools/run_gemini_demo.py`, `nutrition/tests/test_gemini_provider.py` and `docs/nutrition-gemini-demo.md`. The standalone CLI builds a fixed context with eight catalogue IDs, their units and a one-day schedule. It accepts no patient records or user prompt. The API continues to use the offline mock.
- T07 reference verification passed 161 tests and the offline CLI returned one day and three meals with provider `mock`. HTTPX MockTransport exercised the Gemini request, rejection paths and the shared T06 output validator. No real Gemini key or project quota was available in the reference run. The proposed live test model is `gemini-3.5-flash-lite`, which Google lists on its free tier. [Google pricing](https://aistudio.google.com/docs/pricing)
- T07 workstation acceptance. Windows reported 161 passing tests in 10.69 s and the offline CLI passed. One live synthetic call returned `VALID provider=gemini model=gemini-3.5-flash-lite days=1 meals=3 mode=live prompt=synthetic-plan-v1`. This confirms access for the tested call. Project-wide quota and production use were outside this check.

- T08 adds curated retrieval corpus v1.1, an offline TF-IDF/cosine index, a screened general-advice selection and reference queries. The index uses up to three results, a 0.15 threshold and stable ID tie-breaking. Source IDs correspond to returned cards, and the static version 1.0 fallback is used for no matches. Advice cards remain marked for professional review. The mock plan generator and the standalone Gemini probe receive no new content.
- T08 reference verification passed 174 tests on Python 3.11.18. All four reference queries ranked the expected card first. A live Uvicorn request returned HTTP 200 `GENERAL_ONLY`, source `FDA_FOOD_ALLERGIES` and knowledge version `1.1` without provider generation.

- T08 workstation acceptance. Windows reported `174 passed in 7.74s`.
- T09 adds 17 versioned USDA SR Legacy composition records, two documented non-gram conversions and per-meal nutrient calculations. Complete estimates show six totals, coverage and reference forms. Incomplete estimates expose missing rows or conversions with null totals. Three catalogue ingredients remain unmapped. See `docs/nutrition-knowledge.md` for the extraction and `docs/nutrition-contract.md` for the wire shape.
- T09 reference verification passed 184 tests with warnings treated as errors. A live Uvicorn request returned HTTP 200 `VALID` for seven synthetic days, with 17 complete estimates and four partial estimates with null totals. The same outcome was verified in Docker at T10.

- T10 provides `nutrition/tools/run_acceptance.py` and `docs/nutrition-acceptance.md`. The runner checks health, target-specific OpenAPI exposure, the complete daily and weekly mock plans, retrieved advice, referral, absent or preview assessments and structured validation failures. It validates response contracts and checks the fixture allergens, catalogue units and nutrient coverage. It measures sequential localhost p50 and p95 with 10 samples per supported mode.
- T10 reference run on Python 3.11.18 passed 184 pytest cases and 13 live Uvicorn HTTP checks. Reference mock p95 was 3.80 ms daily, 5.50 ms weekly and 1.75 ms advice. These are host measurements. The previously verified T07 live Gemini result remains the evidence for one external synthetic call.
- T10 workstation acceptance. Windows reported `184 passed in 8.52s`. Docker Desktop built `medicare-nutrition:t10` in 35.6 s, with image manifest-list digest `sha256:db7a8d190e50cb24e2f63286af8c64c12aa76baaa3d57d5b44f5965aa621e52b`. The container became healthy and passed all 13 HTTP checks. Docker p95 was 36.53 ms daily, 39.04 ms weekly and 5.96 ms advice across 10 sequential loopback samples per mode. The full evidence and scope are recorded in `docs/nutrition-acceptance.md`.

- Post-merge verification. GitHub PR #1 merged the standalone service into `feature/integration`. The merged snapshot passed all 184 Python tests. The branch now contains Nutrition, the Spring Boot backend, the Next.js frontend and the relocated ML service. [PR #1](https://github.com/eddSaad/MediCare-AI/pull/1)
- Spring baseline at `74964e0`. The Maven Wrapper passed both `AssessmentFlowTest` tests with JDK 21 and the in-memory H2 test profile in the reference environment. The Windows workstation also passed both baseline tests.

- T12 transport adds `NutritionRequest`, `NutritionResponse`, `NutritionProperties` and `NutritionClient` under `backend/src/main/java/com/medicare/backend/nutrition/`. Request and response records map Python snake_case and preserve timestamp, enum, nutrient and provenance fields. The client validates correlation, result status and basic plan shape. The updated configuration defaults the client off and sets a 2 s connect and 65 s read timeout. Real-mode and remote-assessment requests are blocked before transport. Provider error bodies are replaced by sanitized API errors.
- T12 test evidence includes an actual Python-generated response fixture, a loopback HTTP contract suite and an isolated live Java-to-FastAPI check. The live check returned a valid seven-day mock result. The reference Maven suite passed 17 tests on JDK 21, including 15 client tests and two existing Spring tests. The package adds no third-party Maven dependency.

### Integration dependencies

- DEP-01 / T11 — The standalone contribution is already on `feature/integration`. Base T12 on this branch. The separate platform merge into `main` remains pending. At the post-PR check, integration was 11 commits ahead of and 2 behind `main`.
- DEP-02 / ML team — `main` now defines `POST /api/v1/predictions/diabetes`. Spring on the integration branch is configured for `/predict` and defaults to `ML_MODE=static`. Check route, request and response wire compatibility and live model availability after merge. The main ML source reports lower-case labels and Spring normalizes their case. The deployed model artifact and score semantics still need team confirmation. Preserve the training script and new ML changes when checking the merged tree.
- DEP-03–DEP-07 remain as recorded in the specification. T02 has no external service dependency.

### Next action

1. Run the typed transport batch with the Maven Wrapper on Windows.
2. Continue T12 with authenticated assessment lookup through the existing owner-checked service and a synthetic-only end-to-end route test. Persistence follows at T13, then frontend at T14 and T15.
