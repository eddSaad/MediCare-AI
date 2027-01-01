import { formatScore } from "@/lib/format";
import type { RiskLabel } from "@/lib/types";

/** Half-circle gauge showing the risk score. */
export function RiskGauge({ probability, label, preview = false }: { probability: number; label: RiskLabel; preview?: boolean }) {
  const length = Math.PI * 90; // arc length of the half circle (radius 90)
  const filled = length * Math.min(Math.max(probability, 0), 1);
  const tone = preview ? "preview" : label.toLowerCase();

  return (
    <div className="gauge" role="img" aria-label={`Score de risque ${formatScore(probability)}`}>
      <svg viewBox="0 0 220 120" aria-hidden="true">
        <path className="gauge-track" d="M 20 110 A 90 90 0 0 1 200 110" />
        <path className={`gauge-fill gauge-${tone}`} d="M 20 110 A 90 90 0 0 1 200 110" strokeDasharray={`${filled} ${length}`} />
      </svg>
      <div className="gauge-val">
        <div className={`t-num ${preview ? "" : `tc-${tone}`}`}>{formatScore(probability)}</div>
      </div>
    </div>
  );
}
