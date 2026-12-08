# MediCare AI Nutrition progress

## 2026-12-08 · T19 local Compose rehearsal

- Added an opt-in Gemini Compose override with private Spring connectivity, a dedicated outbound network for Nutrition and a file-mounted runtime secret. The acceptance runner and its synthetic fixture are mounted read-only for the local rehearsal.
- The reference Python suite passed 211 tests, including mounted-key loading and startup rejection when the key is missing. Compose v2.40.3 validated the model for the default and Gemini configurations.
- The live Docker runner passed all five checks on 2026-12-08 at 22:46 UTC using `gemini-3.5-flash-lite`, prompt `synthetic-plan-v2` and catalogue `1.1`.
- The browser check on Windows passed. Spring generated and saved the synthetic plan, and the user reopened it from the history backed by PostgreSQL.
- Recovery during the rehearsal: Spring eventually became healthy after a slow startup, and the existing frontend container was then started. Gemini initially returned HTTP 400. The mounted key differed from the key verified on Windows, and recreating only Nutrition with the verified key restored generation. The launch guide now uses the Python hidden prompt.

| Scenario | Windows host, ms | Docker Compose, ms |
| --- | ---: | ---: |
| Daily | 2,052.50 | 6,108.25 |
| Weekly | 4,835.17 | 4,628.03 |
| Vegan daily | 6,070.37 | 5,123.15 |
| Static advice | 7.34 | 20.15 |

Each timing is one local request. The Docker weekly plan used 17 distinct
ingredients over 21 meals. Seventeen meals had complete nutrient estimates,
and four had incomplete estimates.

**Next action** — Publish the local Compose changes for review against `main`.
The remaining T19 milestone is the AWS synthetic deployment. Confirm its
secret source and network configuration, then rerun the same acceptance
scenarios. See [the Compose runbook](nutrition-gemini-compose.md).

## 2026-12-08 · Gemini acceptance runner

- Added an opt-in `--provider gemini` mode to `nutrition/tools/run_acceptance.py`. It exercises daily, weekly, vegan daily and static advice cases over the running FastAPI service and reports provenance, per-case latency and ingredient repetition.
- Added offline runner checks in `nutrition/tests/test_acceptance_runner.py`. The Python 3.12 reference suite passed 209 tests with warnings as errors. The previous mock acceptance suite still passes its 13 checks.
- Windows validation passed all 209 Python tests and all five live runner checks on 2026-12-08 at 21:31 UTC. The service baseline was `1c6014f`. The report used `gemini-3.5-flash-lite`, prompt `synthetic-plan-v2` and catalogue `1.1`. Runner commit `414d43b` was subsequently merged into `main`. See [nutrition-acceptance.md](nutrition-acceptance.md) for the command.

## 2026-12-08 · Gemini meal context and demo portion limits

- Starting point: local Gemini demo commit `6d6544d`, with 197 Windows tests and successful live synthetic browser runs.
- Catalog 1.1 adds a finite positive demo maximum per food and unit. FastAPI rejects malformed or excessive portions before computing nutrients or returning a plan. These ceilings bound synthetic output and have no clinical review. Catalog 1.0 fixtures and previously stored plans remain readable.
- Prompt `synthetic-plan-v2` receives allowed food names, categories, budget bands and portion ceilings, plus the fixture's cuisine, budget level and cooking-time preference. The latter preferences guide generation. The server checks portion ceilings and the existing plan constraints.
- Changed files under `nutrition/` cover the catalogue and versioned model, provider context and prompt, recommendation service, plan validator, mock provider, CLI probe and existing test modules. The frontend and Spring interfaces require no changes.
- The reference and Windows regression suites passed 204 tests. API tests cover the exact oil ceiling, a small excess and the 250 ml regression. Live Windows browser runs passed for both plan sizes and history. The context and portion changes were committed as `1c6014f` and merged into `main` with the Gemini demo.

## 2026-12-07 · Historical milestone and review notes

These entries preserve the project state recorded during the earlier batches.

| Item | State |
| --- | --- |
| Specification | Nutrition cahier des charges V1.0, §§27 and 28 for T18 |
| Active milestone | M6 · T18 — Demo and review documentation ready. Local final diff, publication and team review pending. |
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
| T12 · M4 | 24 tests passed on Windows. Local commits `9b5c8ff` and `086428a`. |
| T13 · M4 | 42 tests passed on Windows. The plan batch is the fourth local commit on the integration worktree. |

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

- T12 workstation verification. On 2026-12-07, the Maven Wrapper passed all 17 tests on Windows with Java 21.0.8, including 15 Nutrition client tests and 2 assessment flow tests. Transport batch committed locally as `9b5c8ff`.
- T12 route batch adds `NutritionController`, `NutritionDemoService`, `NutritionDemoRequest`, `NutritionDemoResponse` and `NutritionDemoFlowTest`. With `NUTRITION_ENABLED=true`, authenticated callers can send `POST /api/nutrition/demo/recommend` with `assessmentId` and `planType` (`advice`, `daily`, `weekly`). Spring checks that the account is active with `CurrentUser.get()` and uses `getMyAssessment()` to enforce ownership. Missing and foreign assessments return the same 404. Spring uses the assessment as an authorization check and sends a fixed synthetic scenario with a fresh timestamp and opaque request ID to FastAPI. The response is camelCase, identifies itself as synthetic and unsaved, and excludes calculations reserved for the full diet-plan DTO.
- T12 route safety boundary. The caller supplies neither patient fields nor a data-mode flag. The static risk assessment remains a preview. The demo does not read or send its health record, demographics, risk score or identifiers. The route is absent when Nutrition is disabled. The eventual `/api/nutrition/plans` route needs the profile and persistence work in T13.
- T12 route verification. The isolated live Spring-to-FastAPI run accepted advice, daily and weekly with HTTP 200 and returned HTTP 404 for a different user's assessment. These produced `GENERAL_ONLY` and zero days, `VALID` and one day, and `VALID` and seven days, respectively. The reference suite passed all 24 tests on JDK 21 using the JUnit Platform Console. The seven route tests cover the valid owner flow, foreign or absent assessment, guest, invalid ID, disabled account and sanitized downstream failure.

- T12 route workstation acceptance. On 2026-12-07, the Maven Wrapper passed all 24 tests on Windows, including the 7 authenticated demo route tests. The route batch was committed locally as `086428a`.
- T13 profile adds the authenticated GET and PUT routes in `NutritionProfileController`, validation and version checking in `NutritionProfileService`, the JPA entity and repository, three DTOs, and `NutritionProfileFlowTest`. `CurrentUser` and `UserRepository` supply an active owner lookup with a write lock for replacements. Hibernate tracks row revisions. The public version starts at 0 for an empty profile, and an outdated write returns HTTP 409. The database owns deletion through its cascading foreign key, following the platform's existing account lifecycle.
- T13 profile storage. `backend/db/migrations/V001__create_nutrition_profiles.sql` adds the PostgreSQL JSONB storage with a unique owner key. It applies once after the baseline `users` table exists. The platform has no automatic migration runner. H2 uses the same entity mapping and creates its own test schema. The profile JSON remains in Spring at this stage. The acceptance suite covers round-trip persistence, update and version conflicts, concurrent creation, user isolation, validation, account status, and account deletion. See `docs/nutrition-contract.md`.

- T13 profile reference acceptance. JUnit on JDK 21 passed all 34 tests on H2. The 10 profile tests also passed against PostgreSQL 17.12 after applying the SQL migration to an isolated reference schema. Both database runs verified that the profile is stored as a JSON object and that concurrent first writes return one success and one version conflict.

- T13 profile workstation acceptance. On 2026-12-07, the Maven Wrapper passed all 34 tests on Windows, including all 10 nutrition profile tests. The profile batch was committed on the integration worktree as the third local commit.
- T13 plan batch implements FR-09 and the synthetic path for FR-17/FR-18. `NutritionPlanController` exposes creation, paginated owner history, detail and deletion. `NutritionPlanService` calls the existing synthetic generator outside a database transaction. `NutritionPlanStore` checks the selected assessment and profile revision, then checks again under the account lock before writing. Plans are immutable, are marked stale on a later profile revision, and store only valid complete outputs. Advice, referral and failing calls leave no row. Actual patient and profile contents remain outside the generated fixture.
- T13 plans use `DietPlan`, `DietPlanRepository`, and `backend/db/migrations/V002__create_diet_plans.sql`. The PostgreSQL table stores the validated engine reply as JSONB and has owner and assessment indexes. Account deletion cascades. Assessment deletion clears the optional reference. Public DTOs expose the saved summary, synthetic result and provenance. The full nutrient estimates remain in the engine payload for later exposure.

- T13 plan reference acceptance. The Maven Wrapper passed 42 tests on Java 21 with H2, and all eight plan tests passed separately on PostgreSQL 17.12 after applying both migrations to the reference schema. A live Spring-to-FastAPI mock run returned 200 for unsaved advice, 201 with seven days for a weekly plan, 200 for owner history and detail, 404 for a foreign detail request, and 204 after deletion.

- T13 plans workstation acceptance. On 2026-12-07, the Maven Wrapper passed all 42 tests on Windows, including the eight plan workflow tests.
- T14 adds the authenticated Next.js `/nutrition` page, desktop and mobile navigation, and the client profile form. It reuses the app session guard, shared components and HTTP client. Form options use the current Nutrition catalogue identifiers. The form handles unconfigured, loading, error, saved, and conflict states. When a save returns 409 it retains the draft and requires an explicit reload before saving again. Unknown screening answers remain explicit.

- T14 reference acceptance passed ESLint, TypeScript and the Next.js production build. Chromium against the running Spring backend verified unauthenticated redirect, first-save validation, a real profile save and reload, preservation of unsaved changes on HTTP 409, retry after a load failure, and mobile navigation without horizontal overflow at 320 px. No frontend dependencies were added.

- T14 workstation acceptance. The user confirmed the Nutrition page working on Windows after pointing Next.js to the T13 Spring backend in the integration worktree on port 8081. The UI is the fifth local commit on that branch.
- T15 adds the assessment shortcut with preselection, preview messaging, versioned generation, recommendation and provenance display, paginated history, owner detail and confirmed deletion. Advice and referrals stay outside history. The UI labels the synthetic result and displays portions and preparation. Estimates remain stored in the backend engine payload and are not exposed by the current public DTO.
- T15 reference acceptance. ESLint and the production Next.js build passed. Chromium against HTTP fixtures matching the Spring contract covered the guest redirect, assessment preselection, advice and referral, 503 recovery, a seven-day program and history, stale indication, responsive layout at 320 px, canceled and confirmed deletion, 404, and the empty assessment state. The separate T13 live Spring-to-FastAPI and ownership tests remain the backend evidence. The three-service Windows browser smoke test is pending.

- T15 workstation verification. On 2026-12-08, the Windows browser received 201 and displayed seven days after Spring was rebuilt. The frontend fix namespaces generator and history React keys, avoiding the collision between assessment ID 1 and history revision 1. The T15 commit is the sixth local commit on the integration worktree. The screenshot verified generation and the history request; deletion and the unsaved-advice case can be reconfirmed during T16 acceptance.
- T16 adds Nutrition to the root Docker Compose configuration. Spring uses `nutrition:8001` on a dedicated internal network. The host ports for frontend, Spring and PostgreSQL are configurable and bound to loopback. One demo flag enables generation in Spring and FastAPI, while FastAPI is kept synthetic-only and uses the mock provider. Compose awaits PostgreSQL and Nutrition health before starting Spring, and Spring health before starting Next.js.
- T16 reference checks. Docker Compose 2.40.3 rendered the default and demonstration configurations. Checks passed for service dependencies, loopback port mapping, CORS and API URL alignment, the private network and matching demo flags. Local protocol probes accepted the intended response and rejected failure responses. FastAPI in production configuration returned 503 with the demo off, 200 with a seven-day synthetic result when enabled, and 422 for real data. Docker Engine was unavailable in the reference workspace, so image builds and the four-container smoke test remain for Windows.

- T16 workstation acceptance. On 2026-12-08, the user confirmed the four-service Compose Nutrition workflow working on Windows. T16 is the seventh local commit on the integration worktree.
- T17 adds `nutrition/tools/run_platform_acceptance.py` and `docs/nutrition-platform-acceptance.md`. The 13 checks exercise two temporary synthetic accounts, profile and assessment ownership, unsaved advice, daily and weekly meal constraints, paginated history, stale-plan behavior and deletion. Both test accounts are cleaned up on success or failure.
- T17 reference evidence. The Nutrition regression suite passed 184 tests, the offline provider probe returned a validated synthetic day, and the Next.js lint and production build passed. The acceptance runner passed its successful contract fixture and failed as expected for service unavailability and a forbidden ingredient, cleaning up both accounts on all paths. The subsequent live Windows Compose result is recorded below. Broader live Gemini evaluation is pending.

- T17 Compose acceptance. On 2026-12-08, all 13 platform acceptance checks passed on Windows, including ownership, plan generation, history, deletion and cleanup of both synthetic accounts. Both test accounts were deleted successfully. The report did not include a source commit. T17 is the eighth local commit on the integration worktree.
- T18 adds the reviewer demo, evidence summary and review checklist in `docs/nutrition-demo.md`, linked from the root README. A read-only GitHub check confirmed `feature/integration` still points to `74964e0`. `main` and integration have diverged, so the Nutrition review targets the integration branch while the separate platform merge is pending.

### Integration dependencies

- DEP-01 / T11 — The standalone contribution is already on `feature/integration`. Base T12 on this branch. The separate platform merge into `main` remains pending. At the post-PR check, integration was 11 commits ahead of and 2 behind `main`.
- DEP-02 / ML team — `main` now defines `POST /api/v1/predictions/diabetes`. Spring on the integration branch is configured for `/predict` and defaults to `ML_MODE=static`. Check route, request and response wire compatibility and live model availability after merge. The main ML source reports lower-case labels and Spring normalizes their case. The deployed model artifact and score semantics still need team confirmation. Preserve the training script and new ML changes when checking the merged tree.
- DEP-03–DEP-07 remain as recorded in the specification. T02 has no external service dependency.

### Next actions recorded for T18

1. Commit the T18 documentation. Verify the local working tree and the whole diff relative to `origin/feature/integration`. Capture the candidate SHA for reviewers.
2. Publish the feature branch and open a draft PR targeting `feature/integration` for team review. Recheck the target if the team integrates the platform into `main` before review.
3. Continue T19 when the ML artifact, AWS deployment decisions and team access are available.

## 2026-12-08 · Gemini in the platform demo

- PR #4 brought the integrated platform into `main` at `1c65f50`. The user validated the release review on Windows.
- The Gemini demo batch adds explicit provider configuration in `nutrition/.env.example` and `app/config.py`, a lifespan-managed HTTP client in `app/main.py`, and validated generation and prompt provenance in the provider and recommendation service. HTTPX is now a runtime dependency.
- Reference verification on Python 3.12 with the pinned dependencies passed all 197 tests with warnings treated as errors. The offline CLI smoke test returned a valid mock plan. Tests cover daily and weekly generation via simulated Gemini HTTP responses, static paths, malformed output, an unknown ingredient, a quota error and a timeout.
- The Windows browser passed live daily and weekly synthetic generation. The Gemini integration was committed as `6d6544d`, then merged with the context and portion changes. The base Compose configuration defaults to mock. The Gemini override is opt-in for synthetic requests.
