# T07 Gemini synthetic probe

The local CLI sends one fixed synthetic day with three slots and an allowlist of eight food IDs and their units. It builds its own context and accepts no patient input, request file or arbitrary prompt. FastAPI still uses the offline mock. The Gemini adapter requests JSON conforming to a schema, then the T06 validator checks the returned ingredient IDs, units, quantities and schedule. Generation output and API keys are omitted from console output. The live mode performs one call, with a 30-second cap and no retries.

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

Paste the key only at the hidden terminal prompt. Do not put it in source code, Git, PowerShell arguments or a message. A successful run prints `VALID provider=gemini model=gemini-3.5-flash-lite days=1 meals=3 mode=live prompt=synthetic-plan-v1`. Record that line or the sanitized error. Google says content submitted to unpaid services can be used for product improvement. Keep this probe synthetic. [Gemini API terms](https://aistudio.google.com/docs/terms)

| Diagnostic | Meaning |
| --- | --- |
| `authentication` | Gemini denied access. Check the key and project permissions in AI Studio. |
| `model_unavailable` | The requested model was unavailable to the project. Confirm the model ID and free-tier access. |
| `quota` | The project exceeded a quota. Check the active limits in AI Studio before attempting another call. |
| `request_rejected` | Gemini rejected the request shape or configuration. Gather the displayed HTTP status. |
| `upstream` or `network` | The service or connection failed. |
| `Demo configuration or provider output was rejected.` | The local probe configuration, JSON envelope or validation did not pass. |
