import { Sparkline } from "./Sparkline";
import { formatNumber } from "@/lib/format";

/** Last value of a measurement, its change since the previous one, and a sparkline. */
export function TrendCard({ label, unit, values, digits = 1 }: { label: string; unit: string; values: number[]; digits?: number }) {
  const last = values[values.length - 1];
  const previous = values[values.length - 2];
  const delta = previous === undefined ? null : last - previous;

  return (
    <div className="card card-pad col gap-8" style={{ padding: 18 }}>
      <span className="t-xs subtle strong">{label}</span>
      <div className="row gap-4" style={{ alignItems: "baseline" }}>
        <span className="t-h2">{last === undefined ? "—" : formatNumber(last, digits)}</span>
        <span className="t-xs subtle">{unit}</span>
      </div>
      <span className="t-xs muted">
        {delta === null ? "Première mesure" : delta === 0 ? "Identique" : `${delta > 0 ? "+" : "−"}${formatNumber(Math.abs(delta), digits)} ${unit}`}
      </span>
      {values.length > 1 && <Sparkline values={values} height={40} label={`Évolution ${label}`} />}
    </div>
  );
}
