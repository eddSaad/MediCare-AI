# MediCare AI Nutrition decisions

Baseline: cahier des charges V1.0, 2026-12-07, §29. This log records decisions used for the implementation and the proposals still pending.

| ID | Status | Decision |
| --- | --- | --- |
| ADR-01, ADR-02 | Confirmed | Nutrition is a dedicated FastAPI service. Spring owns identity, orchestration and persistence. Next.js talks to Spring. |
| ADR-03 | Confirmed | Keep Nutrition stateless. Use the same internal contract with synthetic fixtures and with Spring integration. |
| ADR-04 | Confirmed direction | AWS and PostgreSQL are the deployment direction. Service selection, deployment state and migrations require team confirmation. |
| ADR-05 | Confirmed direction | Use a mock for offline tests and a provider interface. Validate the Gemini model and quota at T07. |
| ADR-06, ADR-07 | V1 design | Support advice, one-day and seven-day plans, French and Moroccan preferences. Layer deterministic rules, retrieval, catalogue, generation and output validation. Add the P1 retrieval work after the P0 path is stable. |
| ADR-08 | Confirmed | P0, then P1, then P2. Delivery follows milestone evidence. |
| ADR-09 | Provisional | Use port 8001 for T02. Settle the recommendation contract and error semantics in T03, and the persistence mapping in T13. |
| ADR-10 | Required | Use synthetic fixtures. Real clinical use requires professional review and an approved privacy framework. |
| ADR-11 | Adopted for T02 · 2026-12-07 | Keep runtime and test dependencies separate. Validate the active configuration at process startup, with mock as the only accepted provider until a provider is implemented. Serve docs in development and use a non-root image with an HTTP health check. |
| ADR-12 | Adopted for T01 · 2026-12-07 | Use root-level `docs/` for the versioned project journal and decisions, following §28 and the requested path. Keep service-specific documentation in `nutrition/README.md`. |

DEP-01 remains open because the platform merge is pending. DEP-02 remains open because the ML route and Spring configuration differ and a deployed model has yet to be verified. DEP-03 through DEP-07 carry forward from §29.
