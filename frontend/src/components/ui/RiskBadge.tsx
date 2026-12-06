import { RISK_LABELS } from "@/lib/labels";
import type { RiskLabel } from "@/lib/types";

/** Risk level: color + shape + text, never color alone. */
export function RiskBadge({ label, preview = false }: { label: RiskLabel; preview?: boolean }) {
  if (preview) return <span className="badge badge-neutral">Aperçu</span>;
  return (
    <span className={`badge risk-${label.toLowerCase()}`}>
      <span className="risk-shape" aria-hidden="true" />
      {RISK_LABELS[label]}
    </span>
  );
}
