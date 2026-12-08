# Gemini synthetic Nutrition demo

## T07 provider probe

The local CLI sends one fixed synthetic day with three slots and an allowlist of eight food IDs and their units. It builds its own context and accepts no patient input, request file or arbitrary prompt. FastAPI defaults to the offline mock. The Gemini adapter requests JSON conforming to a schema, then the T06 validator checks the returned ingredient IDs, units, quantities and schedule. Generation output and API keys are omitted from console output. The live mode performs one call, with a 30-second cap and no retries.

## Windows verification

From `nutrition/` in PowerShell:

```powershell
.\.venv\Scripts\python.exe -m pytest -q -W error
.\.venv\Scripts\python.exe -m tools.run_gemini_demo
```

The offline probe should print `VALID provider=mock model=fixture-v1 days=1 meals=3 mode=offline prompt=not_used`.

### One live call

Create a Gemini API key in a Google AI Studio Free Tier project and confirm that the project has quota for the model before running the live check. Google currently lists free input and output for `gemini-3.5-flash-lite`. Use a different model ID only if AI Studio shows structured JSON support and available free-tier quota for that model. [API keys](https://aistudio.google.com/apikey) · [Pricing](https://aistudio.google.com/docs/pricing) · [Rate limits](https://aistudio.google.com/docs/rate-limits)

```powershell
.\.venv\Scripts\python.exe -m tools.run_gemini_demo --live --model gemini-3.5-flash-lite
```

Paste the key only at the hidden terminal prompt. Do not put it in source code, Git, PowerShell arguments or a message. A successful run prints `VALID provider=gemini model=gemini-3.5-flash-lite days=1 meals=3 mode=live prompt=synthetic-plan-v2`. Record that line or the sanitized error. Google says content submitted to unpaid services can be used for product improvement. Keep this probe synthetic. [Gemini API terms](https://aistudio.google.com/docs/terms)

| Diagnostic | Meaning |
| --- | --- |
| `authentication` | Gemini denied access. Check the key and project permissions in AI Studio. |
| `model_unavailable` | The requested model was unavailable to the project. Confirm the model ID and free-tier access. |
| `quota` | The project exceeded a quota. Check the active limits in AI Studio before attempting another call. |
| `request_rejected` | Gemini rejected the request shape or configuration. Gather the displayed HTTP status. |
| `upstream` or `network` | The service or connection failed. |
| `Demo configuration or provider output was rejected.` | The local probe configuration, JSON envelope or validation did not pass. |

## FastAPI and platform verification

Start in a clean checkout of the merged platform. Install the pinned Nutrition
dependencies and run the regression suite before selecting Gemini. In a Windows
Command Prompt from the repository root:

```bat
cd nutrition
py -3.11 -m venv .venv
.venv\Scripts\python.exe -m pip install -r requirements-dev.txt
.venv\Scripts\python.exe -m pytest -q -W error
set "SYNTHETIC_DEMO_ENABLED=true"
set "SYNTHETIC_DATA_ONLY=true"
set "LLM_PROVIDER=gemini"
set "LLM_MODEL=gemini-3.5-flash-lite"
powershell -NoProfile -Command "$key = Read-Host 'Gemini API key' -AsSecureString; $env:LLM_API_KEY = [System.Net.NetworkCredential]::new('', $key).Password; Remove-Variable key; & '.\.venv\Scripts\python.exe' -m uvicorn app.main:app --host 127.0.0.1 --port 8002"
```

Use a model available to your Google AI Studio project that supports structured
output. The hidden prompt passes the key only through the local process
environment. The FastAPI lifespan owns a shared HTTP client and closes it on
shutdown. Gemini receives the filtered IDs, their names, categories, budget bands, allowed
units and demo quantity limits. It also receives the meal slots, day count and
the synthetic fixture's cuisine, budget level and cooking-time preference. The
latter preferences guide generation. Eligibility, draft validation and
enrichment run in FastAPI. Catalog 1.1 defines the maximum quantity per food and
unit in one meal. These values are synthetic test ceilings. An excessive
quantity returns `502 nutrition_invalid_output` and the draft is discarded.

In a new Command Prompt from the repository root:

```bat
curl.exe -fsS http://127.0.0.1:8002/health
cd backend
set "PORT=8084"
set "CORS_ORIGINS=http://localhost:3001"
set "ML_MODE=static"
set "NUTRITION_ENABLED=true"
set "NUTRITION_BASE_URL=http://127.0.0.1:8002"
mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

In another Command Prompt from the repository root:

```bat
cd frontend
npm.cmd ci
set "NEXT_PUBLIC_API_URL=http://localhost:8084"
npm.cmd run dev -- --port 3001
```

At `http://localhost:3001`, register a test account, create a synthetic
assessment, open Nutrition and save its test profile. The static prediction mode
creates a preview assessment. Generate a one-day plan and a seven-day plan.
Each valid stored plan returns HTTP 201 from Spring, shows Gemini under
**Provenance et sources**, and opens again from history. General advice uses the
local rules and knowledge corpus. Use synthetic data throughout.

| FastAPI result | Meaning |
| --- | --- |
| `GET /health` returns `mode: gemini` | The provider is configured and the app has started. |
| `502 nutrition_invalid_output` | The draft was invalid or failed the shared validation checks. |
| `503 nutrition_unavailable` | Provider access, quota, connectivity or upstream error. Run the CLI probe for a sanitized diagnosis. |
| `504 nutrition_timeout` | The generation deadline elapsed. |

The root Compose demo and its platform acceptance runner continue to use
`mock`. The provider tests use simulated HTTP responses to exercise the live
adapter, including rejection of invalid drafts and real-data input.
