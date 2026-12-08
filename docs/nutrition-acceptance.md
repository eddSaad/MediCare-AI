# Standalone nutrition acceptance

Service baseline: `cecbe38` (T09). This run covers the standalone synthetic mock and the separately validated Gemini probe. It requires no database or platform backend.

## Windows and Docker Desktop

Run from `nutrition/` with Docker Desktop using Linux containers.

```powershell
.\.venv\Scripts\python.exe -m pytest -q -W error
docker build -t medicare-nutrition:t10 .
docker run --rm -d --name medicare-nutrition-t10 -p 127.0.0.1:8010:8001 -e SYNTHETIC_DEMO_ENABLED=true -e SYNTHETIC_DATA_ONLY=true medicare-nutrition:t10
docker inspect --format '{{.State.Health.Status}}' medicare-nutrition-t10
```

Once the container reports `healthy`, run the HTTP acceptance checks and collect the JSON report.

```powershell
.\.venv\Scripts\python.exe -m tools.run_acceptance --target docker --port 8010 --samples 10 --source-commit cecbe38
docker stop medicare-nutrition-t10
```

The expected result is 184 passing pytest cases, a successful build, healthy container, 13 passing HTTP checks and `"passed": true`. The built image uses `APP_ENV=production` and serves no OpenAPI schema. The runner is a host tool and connects only to loopback. It refreshes synthetic assessment timestamps without modifying the fixture file.

For a host run, enable the synthetic demo in your Uvicorn terminal, then run the same acceptance tool with `--target local --port 8001`. This target expects development OpenAPI to be present. To reproduce the earlier separate Gemini acceptance check, follow [the T07 probe](nutrition-gemini-demo.md). The Docker suite uses no Gemini key and makes no live provider calls.

## Gemini evaluation over local HTTP

Start FastAPI in Gemini synthetic demo mode as described in
[nutrition-gemini-demo.md](nutrition-gemini-demo.md). Keep that server open.
From `nutrition/` in a second Windows Command Prompt:

```bat
.venv\Scripts\python.exe -m tools.run_acceptance --provider gemini --port 8002 --source-commit 1c6014f > "%TEMP%\medicare-gemini-acceptance.json"
echo %ERRORLEVEL%
type "%TEMP%\medicare-gemini-acceptance.json"
```

Use the revision of the running service for `--source-commit`. Confirm that
the report shows `"passed": true` and exit code `0`. The runner requires
`gemini` mode on `/health` before it submits requests. It runs four cases:

| Case | Expected outcome |
| --- | --- |
| Daily | Valid one-day plan, with catalogue ingredients and bounded portions |
| Weekly | Valid seven-day plan, with ingredient diversity counters |
| Vegan daily | Valid one-day plan with four slots, vegan and halal candidates, and exclusion of the fixture allergy |
| Advice | `GENERAL_ONLY`, expected advice source and static provenance |

Each plan scenario can use one live provider call. There are no repeated
latency samples in Gemini mode. The runner's timings measure one local HTTP
request per case. `repeated_ingredient_uses` counts ingredient occurrences
after the first occurrence of each ID across a plan. This is a descriptive
metric. The gate checks response structure, catalogue consistency, portions
and provenance. The report excludes keys and raw requests and responses.
Unexpected HTTP results include a sanitized code when available. The runner
continues with later scenarios after a failed plan.

This run exercises FastAPI directly. The browser and persistence acceptance
runs remain the evidence for the integrated flow.

## Reference evidence

The Python 3.11.18 reference run passed 184 tests. Live Uvicorn passed 13 HTTP checks. Both daily and weekly plans matched the wire schema and fixture catalogue, with no declared peanut allergen in the returned plans. Advice, high-risk, referral, missing-assessment and static-preview requests returned their expected safe outcomes. Invalid height, unknown allergy and real-mode requests returned structured 422 errors. The weekly plan exposed 17 complete and four incomplete meal estimates. No incomplete meal had totals. The 17 distinct weekly ingredient IDs are a descriptive measure of this one deterministic fixture.

| Mock outcome | Samples | p50, ms | p95, ms |
| --- | ---: | ---: | ---: |
| Daily | 10 | 3.07 | 3.80 |
| Weekly | 10 | 4.44 | 5.50 |
| Advice | 10 | 1.22 | 1.75 |

These sequential loopback timings cover HTTP request and response on the reference host. They exclude server startup and post-response validation in the runner, and cannot establish production latency. The p95 uses nearest rank. Run the Docker checks to obtain workstation-specific evidence. The current Docker build and its acceptance results are pending at preparation time.

The earlier T07 workstation check returned one valid one-day Gemini plan with three meals using `gemini-3.5-flash-lite`. This confirms live access and response validation for one synthetic call. Provider rejection and timeout paths are covered by offline injected tests. The report retains no API key or real patient data.

## Scope before the first PR

- The mock accepts synthetic data only and leaves demo generation off by default. The live Gemini probe is a separate opt-in CLI.
- This is engineering acceptance for the standalone service. Professional review, live clinical use, user ownership and persistence, frontend behavior, and production network policy belong to later checks.
- Recheck the platform merge before creating `feature/nutrition-recommendation` from the updated upstream `main`. Carry the nutrition folder and its scoped documentation into that branch. Preserve the platform and ML changes.
