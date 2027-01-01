import { AlertTriangle } from "lucide-react";
import { FIELDS, displayValue } from "@/lib/assessment";
import type { Assessment } from "@/lib/types";

const FIELD_BY_TEST = { HBA1C: FIELDS.hba1c, FASTING_GLUCOSE: FIELDS.fastingGlucose };

/** Shown beside the score, whatever it is: the model does not use HbA1c or fasting glucose. */
export function DiabetesRangeAlert({ assessment }: { assessment: Assessment }) {
  const tests = assessment.diabetesRangeTests;
  if (!tests.length) return null;

  const values = tests
    .map((test) => `${FIELD_BY_TEST[test].label} : ${displayValue(FIELD_BY_TEST[test], assessment.healthRecord[FIELD_BY_TEST[test].key])}`)
    .join(" · ");
  return (
    <div className="banner banner-error" role="alert">
      <AlertTriangle size={20} aria-hidden="true" />
      <span>
        <strong>{values}.</strong> {tests.length > 1
          ? "Ces valeurs sont dans la zone du diabète et doivent être vérifiées"
          : "Cette valeur est dans la zone du diabète et doit être vérifiée"} par un médecin, quel que soit le score. Le score ne tient pas compte de ces analyses.
      </span>
    </div>
  );
}

/** Short marker for lists. */
export function DiabetesRangeBadge({ assessment }: { assessment: Assessment }) {
  if (!assessment.diabetesRangeTests.length) return null;
  return <span className="badge badge-danger"><AlertTriangle size={14} aria-hidden="true" /> Analyse à vérifier</span>;
}
