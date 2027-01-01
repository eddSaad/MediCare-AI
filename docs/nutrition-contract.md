# Nutrition HTTP contract v1.0

Internal endpoint: `POST /api/v1/nutrition/recommend`. Send the versioned JSON request with `Content-Type: application/json`. In development, inspect the request, status-discriminated success response and errors at `/openapi.json` or `/docs`.

| HTTP status | Body | T06 behavior |
| --- | --- | --- |
| 200 | `VALID`, `GENERAL_ONLY` or `REFERRED`, selected by `status` | Returned by an enabled data mode. |
| 422 | `error.code = validation_error` and field details | Returned for invalid input. Details omit original values and unknown field names. |
| 502 | `error.code = nutrition_invalid_output` | Returned when the provider output fails validation or still contains a declared allergen. |
| 503 | `error.code = nutrition_unavailable` | Returned when the demo is disabled or the provider is unavailable. |
| 504 | `error.code = nutrition_timeout` | Returned when a provider attempt exceeds the configured timeout. |

The executable example request is `nutrition/tests/fixtures/recommendation_request.json`. `GET /health` reports process health. A healthy process can still return 503 from `/recommend` while the demo is disabled.

## Real data mode

`REAL_DATA_ENABLED` is off by default and needs `SYNTHETIC_DATA_ONLY=false`. Docker Compose turns it on. Spring then sends `data_mode: "real"`, and the response repeats it in `metadata.data_mode`.

| Case | Result |
| --- | --- |
| `source: "static"`, preview, missing or older than 7 days | General advice only. |
| HIGH risk | General advice only. |
| HbA1c ≥ 6.5 % or fasting glucose ≥ 126 mg/dL | General advice only, and the message tells the user to see a doctor. The model ignores these values, so a LOW score cannot be trusted alone. |
| Diagnosed diabetes, pregnancy, symptoms and the other medical answers | Referred to a health professional. |
| Unknown allergies or an unanswered safety question | 422. No plan. |

Declared allergens are removed from the food list before generation. The finished plan is then checked again against the catalogue, without using that list. If one remains, the whole plan is refused with 502 and nothing is saved. The catalogue has 20 foods and does not cover traces or cross-contamination.

### What Gemini receives

Only the number of days, the meal slots, the allowed foods and three preferences: cuisine, budget level and cooking time. A cuisine the service does not know is not sent. No age, weight, risk score, allergy or health answer is sent. `nutrition/tests/test_real_data.py` checks the exact HTTP body.

Limit: the allowed-food list can hint at an allergy or a diet. If peanuts are missing from it, a reader who knows the catalogue could guess why. The list carries no name or account identifier.

## Run the synthetic mock demo

From `nutrition/` in PowerShell, opt in for the current terminal and start Uvicorn.

```powershell
$env:SYNTHETIC_DEMO_ENABLED = 'true'
$env:SYNTHETIC_DATA_ONLY = 'true'
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8001
```

In a second PowerShell terminal, also in `nutrition/`, load the synthetic fixture and refresh its synthetic timestamp.

```powershell
$payload = Get-Content .\tests\fixtures\recommendation_request.json -Raw -Encoding UTF8 | ConvertFrom-Json
$payload.assessment.assessed_at = [DateTime]::UtcNow.ToString('o')
$result = Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8001/api/v1/nutrition/recommend' -ContentType 'application/json' -Body ($payload | ConvertTo-Json -Depth 20)
$result.status
$result.metadata.provider
$result.days.Count
```

The weekly fixture should print `VALID`, `mock`, and `7`. Leave the service bound to loopback for the local demo. Stop Uvicorn when finished.

The mock generates deterministic sample portions without networking. It receives eligible food IDs, permitted units and schedule dimensions. Screening and referral run first. General advice uses the static source-linked draft cards. The server validates draft shape and ingredient membership, fills in catalogue labels, and omits nutrient values. Runtime settings must explicitly enable the demo and keep `SYNTHETIC_DATA_ONLY=true`. The seven-day freshness setting governs synthetic assessments only. Requests marked `real` are rejected unless real data mode is enabled.

## Spring to Python mapping for T12

Build the request in Spring from the selected assessment and its recorded health snapshot. Keep user ownership checks and storage in Spring.

| Spring source | Python field |
| --- | --- |
| `healthRecord.age`, `healthRecord.gender` | `patient.age`, `patient.gender`. |
| `healthRecord.heightCm`, `healthRecord.weightKg`, `healthRecord.bmi` | `patient.height_cm`, `patient.weight_kg`, `patient.bmi`. Python recalculates BMI from the two measurements when available. |
| `healthRecord.hba1c`, `healthRecord.fastingGlucose` | `patient.hba1c_percent`, `patient.fasting_glucose_mg_dl`. Preserve units and nulls. |
| `AssessmentResponse.createdAt`, `preview` | `assessment.assessed_at` as an offset-aware ISO timestamp, `assessment.preview` as a JSON boolean. |
| `AssessmentResponse.riskLabel`, `probability`, `modelName`, `modelVersion` | `assessment.risk_label`, `assessment.probability`, `assessment.model_name`, `assessment.model_version`. |
| Trusted assessment provenance | `assessment.source`. Choose `static` for the placeholder, `remote` for verified real model provenance and `synthetic` for test fixtures. Use null if no assessment is available. |
| Spring-generated correlation ID and configuration | `request_id`, `data_mode`. Spring supplies both. Runtime authorization decides whether the claimed mode is allowed before any provider is connected. |
| User's selected plan and nutrition profile | `plan_type`, `nutrition_profile`. Map options to the documented wire values and preserve `unknown` screening answers. |

Use the union discriminator to deserialize successful responses. Compare the response `request_id`, `schema_version`, `plan_type` and meal count with the submitted request before persistence. Keep error envelopes separate from successful results. Forward only fields defined by this contract. Clinical eligibility, catalogue verification, source verification and provider calls are separate implementation tasks.

## Optional meal nutrient estimates

On synthetic `VALID` plans, `days[].meals[].nutrients` can be an object. Preserve support for null for consumers of earlier prototype responses. The object carries `composition_version`, `status`, the documented and total ingredient counts, `coverage_fraction`, `sources`, `uncovered` and `totals`.

| Status | Meaning | Totals |
| --- | --- | --- |
| `complete` | All ingredient entries have composition and a supported mass conversion. | The six named quantities in their explicit units. |
| `partial` | At least one ingredient is covered and at least one is missing data. | Null. |
| `unavailable` | No ingredient has both the composition and the conversion required. | Null. |

`sources` identifies the FDC record, source form, gram weight and any food-specific conversion. Display totals with the source forms and coverage. An uncovered ingredient has a reason code such as `missing_composition` or `missing_conversion`. Coverage counts ingredient entries and does not describe mass coverage. A null total should display as unavailable rather than as zero. Advice and referral responses have no meals.

## Spring nutrition profile

This authenticated resource resolves the owner from the bearer token. Profile storage is independent of the synthetic recommendation toggle. Screening values and preferences stay in Spring's database in this milestone.

| Request | Result |
| --- | --- |
| GET /api/nutrition/profile | 200 with `configured`, `version`, `updatedAt` and `profile`. An untouched account has version 0 and null profile and timestamp. |
| PUT /api/nutrition/profile | 200 with the saved representation. Use version 0 for the first write and the version returned by GET or PUT for subsequent writes. |
| Missing token | 401 |
| Disabled account | 403 with `account_disabled` |
| Outdated version | 409 with `nutrition_profile_version_conflict`. Reload the profile before editing it again. |
| Invalid profile fields or combinations | 422 with field-level details in the platform error envelope. |

Example PUT body with synthetic data:

```json
{
  "version": 0,
  "profile": {
    "objectives": ["BALANCED", "PREVENTION"],
    "allergyStatus": "DECLARED",
    "allergies": ["PEANUT"],
    "dietaryRestrictions": ["HALAL"],
    "dislikedFoods": [],
    "budgetLevel": "LOW",
    "budgetMad": 35.50,
    "cuisine": "moroccan",
    "cookingTimeMinutes": 30,
    "mealsPerDay": 3,
    "screening": {
      "diagnosedDiabetes": "no",
      "pregnancy": "unknown",
      "kidneyDisease": "no",
      "eatingDisorder": "no",
      "hypoglycemiaRiskMedication": "no",
      "concerningSymptoms": "no",
      "otherMedicalCondition": "no"
    }
  }
}
```

The preferences and screening fields are replaced together. Language defaults to `fr`. An optional daily budget in MAD must be positive, with up to eight integer digits and two decimal places. Screening uses explicit `yes`, `no` and `unknown`, and a saved profile does not imply eligibility for a personalized plan. The Python engine remains responsible for checking supported catalogue codes and the safety conditions for generation.

The PostgreSQL migration is `backend/db/migrations/V001__create_nutrition_profiles.sql`. It applies once to an existing schema that already has `users`, before starting the updated application when using migration-managed schema. The repository has no automatic migration runner at this point. H2 tests create their own schema from the JPA mapping. The unique owner key and `ON DELETE CASCADE` enforce profile ownership cardinality and cleanup when the account is deleted.

## Saved plans

These endpoints use the active account from the bearer token. `POST /api/nutrition/plans` requires Nutrition to be enabled in Spring and FastAPI. History remains readable when generation is disabled.

| Request | Result |
| --- | --- |
| POST /api/nutrition/plans | Body `{"assessmentId":123,"planType":"daily","profileVersion":1}`. Returns 201 with a Location header for a saved daily or weekly plan, or 200 with `plan: null` for advice or referral. |
| GET /api/nutrition/plans?page=0&size=20 | 200 with `items`, `page`, `size`, `totalItems` and `totalPages`. Newest first with ID as a tie-breaker. Size 1–100. |
| GET /api/nutrition/plans/{id} | 200 with the saved summary, recommendation and provenance. |
| DELETE /api/nutrition/plans/{id} | 204 for an owned plan. Missing and foreign IDs return the same 404 for both detail and deletion. |

Creation checks the assessment and current saved profile before calling FastAPI. A missing profile or a stale profile version returns 409. Spring repeats the account, owner and version checks before saving. Generated plans record the profile revision observed at request time. Generation uses the saved profile, the chosen assessment and its health record, all looked up by the signed-in user. `syntheticDemo` is true for mock plans and for older plans made from the fictional patient. `profileUsed` is false for those older plans only, because they ignore the allergies of the user. A later profile edit makes prior plans stale, including edits unrelated to safety.

Only valid complete plans are stored. A failed call, advice or referral produces no history row. The stored JSONB result is immutable and retains the validated engine payload and source metadata. The public demo projection exposes meals, portions and provenance, while nutrient estimates remain in the persisted engine payload. The current implementation does not provide an idempotency key, so a second successful creation is a distinct plan.

Apply `backend/db/migrations/V002__create_diet_plans.sql` after the account and assessment tables and the profile migration exist. The owner foreign key cascades on account deletion. The assessment foreign key is nullable and clears the reference if that assessment is deleted. Deleting a plan does not remove its assessment.
