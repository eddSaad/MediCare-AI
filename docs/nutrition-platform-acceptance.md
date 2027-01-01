# Nutrition platform acceptance

T17 covers the synthetic demonstration on the local Compose stack. Use the same source revision for the four services and run the regression commands before recording acceptance.

## Integrated checks

Run the following from the root of the Windows worktree in `cmd.exe`. The Compose project uses the T16 example ports and must have `NUTRITION_ENABLED=true` and `ML_MODE=remote`, because a static result gives general advice only. For different ports, pass their values to the runner. The runner only connects to loopback.

```cmd
docker compose -p medicare-t16 ps
cd nutrition
"%USERPROFILE%\OneDrive\Documents\GitHub\MediCare-Nutrition-Local\nutrition\.venv\Scripts\python.exe" -m tools.run_platform_acceptance --backend-port 18080 --frontend-port 13000
```

The JSON report has 13 checks including account cleanup. The exit code is 0 for a passing report and 1 on failure. The runner stops dependent steps on the first failure. It creates two random synthetic accounts and attempts to delete both at the end, including on a failed check. Existing accounts are outside its scope. It reports step names, status mismatches and elapsed time without printing session tokens, passwords or submitted fields. The optional `--source-commit` adds traceability to an archived result.

| Area | Expected result |
| --- | --- |
| Access | The Next.js route returns its page shell. Anonymous Spring profile and history reads return 401. |
| Profile | A new profile starts at revision 0. Saving preserves an explicit unknown screening answer. The other account has a separate profile. |
| Assessment | A synthetic evaluation in static preview can be selected by its owner. Foreign assessment detail and generation return 404. |
| Generation | Advice returns 200 without a history row. Daily and weekly programs return 201, with one or seven ordered days and three meals each. Ingredient IDs and units match the catalogue, quantities are positive and the mock fixture's peanut allergen is excluded. |
| History | Only the owner's plans appear. Newest comes first and pagination is stable. Foreign detail and deletion return 404. |
| Lifecycle | An incorrect profile version returns 409. A later profile save marks an old plan stale. Owner deletion returns 204 and leaves the other plan intact. |

Browser verification uses [Nutrition](http://localhost:13000/nutrition) with a separate synthetic account. Open Nutrition from a synthetic assessment, save the profile to check for the duplicate-key regression, generate the weekly demo, reload its detail from history, then cancel and confirm deletion. General advice should appear without a saved entry. The browser test covers behavior after hydration, which an HTTP page-shell check alone cannot verify.

## Component regressions

Run each command from its component directory. Use the existing Windows Python 3.11 virtual environment for Nutrition. The Spring tests use H2 and exercise HTTP error handling, ownership and persistence. The frontend build includes TypeScript.

| Directory | Commands | Reference |
| --- | --- | --- |
| `nutrition` | `python -m pytest -q -W error` | 184 tests passed during T17. |
| `backend` | `mvnw.cmd test` | 42 tests passed in the T13 reference and on Windows. No Java changes in T17. |
| `frontend` | `npm.cmd run lint`, `npm.cmd run build` | Both passed during T17 with the two distinct React key prefixes. |

The T17 runner was exercised against a local Spring-contract test double backed by the actual FastAPI mock. It passed the complete successful path, and correctly failed and cleaned up both accounts when the double returned 503 or a forbidden ingredient. The earlier T13 and T16 evidence covers the live application. Run the new runner against the live Compose stack before recording the T17 integrated result.

## Provider evaluation and scope

Run `python -m tools.run_gemini_demo` from `nutrition` for the offline provider check. The isolated Gemini probe previously passed once on the workstation with a synthetic daily scenario. The active HTTP service and Compose use the deterministic mock. For a separate live provider evaluation, repeat the isolated synthetic probe at least three times per eligible scenario and record outcomes and latency. The probe asks for an API key in the terminal with hidden input. Multiple live runs and a broader Gemini scenario evaluation are pending.

Plans use the saved profile and the chosen assessment of the test account. Clinical guard scenarios and provider rejection cases are covered by the Python tests and the earlier standalone acceptance. The demo displays meals, portions and provenance. Detailed nutrient estimates remain in the stored engine result. Real inference and AWS deployment are outside this local acceptance.

## HTTPS

GitHub Actions runs the same scenario through Caddy, with `--base-url https://localhost:8443 --ca-file caddy.crt` instead of the two ports.
