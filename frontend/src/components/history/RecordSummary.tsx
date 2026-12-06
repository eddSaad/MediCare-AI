import { REVIEW_STEP, STEPS, displayValue } from "@/lib/assessment";
import type { HealthRecord } from "@/lib/types";

/** The inputs of one health record, grouped like the assessment steps. */
export function RecordSummary({ record }: { record: HealthRecord }) {
  return (
    <div className="grid-2">
      {STEPS.slice(0, REVIEW_STEP).map((step) => (
        <div key={step.name} className="col gap-8">
          <h3 className="t-label">{step.title}</h3>
          <dl className="col gap-8" style={{ margin: 0 }}>
            {step.fields(record).map((f) => (
              <div key={f.key} className="row between" style={{ borderBottom: "1px solid var(--border)", paddingBottom: 6 }}>
                <dt className="t-sm muted">{f.kind === "choice" && f.short ? f.short : f.label}</dt>
                <dd className="t-sm strong" style={{ margin: 0, textAlign: "right" }}>{displayValue(f, record[f.key])}</dd>
              </div>
            ))}
          </dl>
        </div>
      ))}
    </div>
  );
}
