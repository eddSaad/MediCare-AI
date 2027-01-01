# MediCare AI Nutrition demo and review

## Start the local stack

From the repository root, use the [Compose startup instructions](../README.md#nutrition-demo). They start the app at [localhost:13000](http://localhost:13000) and publish Spring at [localhost:18080](http://localhost:18080) on loopback. Set `ML_MODE=remote` for the scripted walkthrough (a static result gives general advice only) and keep `NUTRITION_ENABLED=true`. PostgreSQL uses the selected Compose project's volume.

## Demonstrate the synthetic workflow

1. Register a fictional local account such as `reviewer.nutrition@example.test`. Choose a password for that local account.
2. Open **Nutrition**. Pick **Alimentation équilibrée**, set **Arachides** as a declared allergen and save. Answer **Non** to every safety question: one **Je ne sais pas** blocks the plan, which you can also demonstrate.
3. Create a fictional evaluation using the sample below. Open its detail and select **Ouvrir Nutrition**. The form should preselect this evaluation.
4. Select **Programme 7 jours** and generate. Open any day to see ingredients, quantities and preparation. The demo label stays visible with the mock provider. Open **Provenance et sources** to inspect the mock engine and rule version.
5. Open the saved program from **Historique des programmes** and refresh its detail page. Return to the profile and change the preparation time. The history should indicate that the profile changed since the plan was created.
6. Generate **Conseils généraux** and confirm the history count stays the same. Delete the weekly program from its detail page and confirm it disappears.

### Fictional evaluation inputs

| Field | Value |
| --- | --- |
| Age, sex and education | 43 years, male, university degree |
| Height, weight, waist and hip | 178 cm, 84 kg, 95 cm, 99 cm |
| Blood pressure, cholesterol and medication | Yes, no, no |
| Sleep and smoking | 7.5 hours, has smoked before, currently does not smoke |
| Vigorous activity | 3 times per week, 45 minutes |
| HbA1c and fasting glucose | 5.6%, 113 mg/dL |

Spring sends the saved profile and the selected assessment to FastAPI, after checking that both belong to the signed-in user. The profile version protects the save against concurrent edits. The UI labels mock plans as a demonstration. These fictional inputs carry no clinical significance.

## Evidence for reviewers

| Check | Evidence |
| --- | --- |
| Python regression | 184 tests passed with warnings treated as errors during T17. |
| Spring regression | 42 tests passed on Windows and in the Java 21 reference build. The profile and plan suites were also exercised against PostgreSQL 17.12 in the reference environment. |
| Frontend | ESLint and the Next.js production build passed after the React key correction. |
| Windows browser | T15 confirmed a saved seven-day result through Next.js, Spring and FastAPI. T16 confirmed the Compose workflow. |
| Windows Compose API | All 13 T17 checks passed on 2026-12-08, including profile isolation, rejection of foreign assessment and plan access, daily and weekly generation, history and cleanup. |
| Gemini | One earlier live synthetic probe passed. Repeatability across multiple live calls remains open. The Compose runtime uses the deterministic mock. |

The [acceptance guide](nutrition-platform-acceptance.md) documents the repeatable command. See the [API contract](nutrition-contract.md) and [progress journal](progress.md) for decisions and outcomes.

## Review checklist

- [ ] Confirm the PR base is `feature/integration` and the diff contains the Nutrition changes and their platform wiring.
- [ ] Review the account-scoped queries, transaction boundaries and cascading cleanup.
- [ ] Review the private Nutrition network, synthetic flags and ignored local environment files.
- [ ] Review Next.js navigation, preview messaging, saved and unsaved results, and deletion.
- [ ] Check CI or rerun the local recipe and attach the tested commit SHA to the PR.
- [ ] Confirm the team's migration process before a managed PostgreSQL deployment.

The Compose stack is a local synthetic demonstration. The live ML artifact, repeated live Gemini evaluation, exposure of nutrient estimates in the public UI, team-managed database migrations, AWS deployment and clinical review remain pending.
