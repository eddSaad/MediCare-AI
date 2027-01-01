"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { AlertTriangle, Info, Loader2, UserRound } from "lucide-react";
import { ChoiceGroup, Field, NumberInput } from "@/components/ui/fields";
import { Disclaimer } from "@/components/ui/Disclaimer";
import { EmptyState, ErrorBanner, Skeleton } from "@/components/ui/states";
import { ApiError, assessmentApi } from "@/lib/api";
import { FieldDef, FieldKey, REVIEW_STEP, STEPS, displayValue, stepErrors, toRequest } from "@/lib/assessment";
import { bmi, formatDate, formatNumber } from "@/lib/format";
import { useLoad } from "@/lib/useLoad";
import type { AssessmentPrefill, AssessmentValues } from "@/lib/types";
import { RequireSession } from "@/components/layout/RequireSession";

type Phase = "form" | "analyzing" | "unavailable";
type FieldValue = number | string | boolean | null;

export default function AssessmentPage() {
  return (
    <RequireSession>
      <Assessment />
    </RequireSession>
  );
}

function Assessment() {
  const { data: prefill, error, loading } = useLoad(assessmentApi.prefill);

  if (loading) return <Skeleton height={180} count={3} />;
  if (error || !prefill) return <ErrorBanner message="Impossible de préparer le formulaire." />;

  const age = prefill.values.age;
  if (age !== null && (age < 18 || age > 80)) {
    return (
      <section className="card">
        <EmptyState
          icon={<UserRound size={28} />}
          title="Évaluation non disponible"
          text={`Le modèle est conçu pour les adultes de 18 à 80 ans. Votre profil indique ${age} ans. Si c’est une erreur, corrigez votre date de naissance.`}
          action={<Link href="/profile" className="btn btn-secondary">Vérifier mon profil</Link>}
        />
      </section>
    );
  }
  return <AssessmentForm prefill={prefill} />;
}

/** Multi-step form, prefilled from the latest health record, lab tests and profile. */
function AssessmentForm({ prefill }: { prefill: AssessmentPrefill }) {
  const router = useRouter();
  const [values, setValues] = useState<AssessmentValues>(prefill.values);
  const [step, setStep] = useState(0);
  const [maxStep, setMaxStep] = useState(prefill.lastRecordAt ? REVIEW_STEP : 0);
  const [showErrors, setShowErrors] = useState(false);
  const [serverErrors, setServerErrors] = useState<Partial<Record<FieldKey, string>>>({});
  const [phase, setPhase] = useState<Phase>("form");

  const previous = prefill.lastRecordAt ? prefill.values : null;
  // Client checks win: a cleared server error (undefined) must not hide them
  const errors = { ...serverErrors, ...(showErrors ? stepErrors(step, values) : {}) };
  const current = STEPS[step];

  // Choice values come from the enum label maps, so they always match the field type
  const set = (key: FieldKey, value: FieldValue) => {
    setValues((v) => ({ ...v, [key]: value }) as AssessmentValues);
    setServerErrors((e) => ({ ...e, [key]: undefined }));
  };

  function next() {
    if (Object.keys(stepErrors(step, values)).length) {
      setShowErrors(true);
      return;
    }
    setShowErrors(false);
    setStep(step + 1);
    setMaxStep(Math.max(maxStep, step + 1));
  }

  async function analyze() {
    setPhase("analyzing");
    try {
      const assessment = await assessmentApi.create(toRequest(values));
      router.push(`/assessments/${assessment.id}`);
    } catch (err) {
      if (err instanceof ApiError && err.code === "validation_error") {
        // Show the backend errors on their fields and go back to the first step concerned
        const byField = Object.fromEntries(err.details.map((d) => [d.field, d.message])) as Partial<Record<FieldKey, string>>;
        setServerErrors(byField);
        const firstStep = STEPS.findIndex((s) => s.fields(values).some((f) => byField[f.key]));
        setStep(firstStep >= 0 ? firstStep : 0);
        setPhase("form");
      } else {
        setPhase("unavailable");
      }
    }
  }

  if (phase === "analyzing") {
    return (
      <section className="card card-pad empty" role="status">
        <Loader2 size={40} className="spin" aria-hidden="true" />
        <h2 className="t-h2">Analyse en cours…</h2>
        <p className="muted">Cela prend généralement quelques secondes.</p>
      </section>
    );
  }

  if (phase === "unavailable") {
    return (
      <section className="card card-pad empty" role="alert">
        <span className="empty-ico" style={{ background: "var(--high-bg)", color: "var(--high)" }}><AlertTriangle size={28} /></span>
        <h2 className="t-h2">Service de prédiction indisponible</h2>
        <p className="muted" style={{ maxWidth: 480 }}>
          Le calcul n’a pas pu aboutir et aucun score n’a été calculé. Vos réponses sont conservées : réessayez plus tard, sans tout ressaisir.
        </p>
        <div className="row-wrap" style={{ justifyContent: "center" }}>
          <button type="button" className="btn btn-primary" onClick={analyze}>Réessayer</button>
          <Link href="/dashboard" className="btn btn-secondary">Retour au tableau de bord</Link>
        </div>
      </section>
    );
  }

  return (
    <div className="col gap-24" style={{ maxWidth: 920 }}>
      <div className="col gap-4">
        <h1 className="t-h1">Nouvelle évaluation</h1>
        <p className="muted">Étape {step + 1} sur {STEPS.length} · {current.name}</p>
      </div>

      {prefill.lastRecordAt && (
        <div className="banner">
          <Info size={20} aria-hidden="true" />
          <span>
            Prérempli depuis votre dossier du <strong>{formatDate(prefill.lastRecordAt)}</strong>. Vérifiez et mettez à jour
            ce qui a changé. Les champs modifiés portent le badge <span className="badge badge-upd">Mis à jour</span>.
          </span>
        </div>
      )}

      <ol className="stepper" aria-label="Étapes">
        {STEPS.map((s, i) => (
          <li key={s.name} className={`step ${i < step ? "done" : i === step ? "cur" : ""}`} aria-current={i === step ? "step" : undefined}>
            <span className="step-bar" />
            <button type="button" className="step-txt" disabled={i > maxStep} onClick={() => setStep(i)}>
              <span className="step-num">{i < step ? "✓" : i + 1}</span>
              {s.name}
            </button>
          </li>
        ))}
      </ol>

      <section className="card card-pad col gap-24">
        <div className="col gap-4">
          <h2 className="t-h2">{current.title}</h2>
          <p className="muted">{current.intro}</p>
        </div>

        {showErrors && Object.keys(errors).some((k) => errors[k as FieldKey]) && (
          <ErrorBanner message={`Corrigez ${Object.values(errors).filter(Boolean).length} champ(s) avant de continuer.`} />
        )}

        {step === REVIEW_STEP ? (
          <Review values={values} onEdit={setStep} />
        ) : (
          <div className="form-grid">
            {current.fields(values).map((field) => (
              <FormField
                key={field.key}
                field={field}
                values={values}
                error={errors[field.key]}
                updated={previous !== null && previous[field.key] !== values[field.key]}
                hint={clinicalHint(field.key, prefill)}
                onChange={(value) => set(field.key, value)}
              />
            ))}
            {step === 1 && <BodyIndicators values={values} />}
          </div>
        )}

        {step === REVIEW_STEP && <Disclaimer />}

        <div className="row between">
          <button type="button" className="btn btn-secondary" disabled={step === 0} onClick={() => { setShowErrors(false); setStep(step - 1); }}>
            Précédent
          </button>
          {step === REVIEW_STEP ? (
            <button type="button" className="btn btn-primary btn-lg" onClick={analyze}>Analyser</button>
          ) : (
            <button type="button" className="btn btn-primary" onClick={next}>Continuer</button>
          )}
        </div>
      </section>
    </div>
  );
}

function FormField({ field, values, error, updated, hint, onChange }: {
  field: FieldDef;
  values: AssessmentValues;
  error?: string;
  updated: boolean;
  hint?: string;
  onChange: (value: FieldValue) => void;
}) {
  const value = values[field.key];
  const wide = field.kind === "choice" && field.key !== "gender" && field.key !== "vigorousActivityUnit";

  return (
    <Field id={field.key} label={field.label} error={error} hint={hint ?? (field.kind === "number" ? field.hint : undefined)} updated={updated} className={wide ? "full" : ""}>
      {field.kind === "number" ? (
        <NumberInput id={field.key} value={value as number | null} unit={field.unit} step={field.integer ? 1 : 0.1} invalid={!!error} onChange={onChange} />
      ) : (
        <ChoiceGroup name={field.key} options={field.options} value={value as string | boolean | null} stack={field.stack} onChange={onChange} />
      )}
    </Field>
  );
}

/** Where HbA1c and glucose come from. */
function clinicalHint(key: FieldKey, prefill: AssessmentPrefill) {
  const takenOn = key === "hba1c" ? prefill.hba1cTakenOn : key === "fastingGlucose" ? prefill.fastingGlucoseTakenOn : undefined;
  if (takenOn === undefined) return undefined;
  if (takenOn) return `Dernière analyse du ${formatDate(takenOn)} · modifiable`;
  return prefill.values[key] === null ? "Aucune analyse enregistrée : saisissez la valeur de votre dernier bilan." : "Valeur de votre dernière évaluation · modifiable";
}

/** Live BMI and waist-to-hip ratio, for information only (the model computes its own). */
function BodyIndicators({ values }: { values: AssessmentValues }) {
  const bodyMassIndex = bmi(values.heightCm, values.weightKg);
  const ratio = values.waistCm && values.hipCm ? values.waistCm / values.hipCm : null;
  return (
    <div className="full grid-2" style={{ gap: 12 }}>
      <div className="disclaimer col gap-4">
        <span className="t-xs strong">IMC · à titre indicatif</span>
        <span className="t-h2" style={{ color: "var(--ink)" }}>{formatNumber(bodyMassIndex)}</span>
      </div>
      <div className="disclaimer col gap-4">
        <span className="t-xs strong">Rapport taille / hanches · à titre indicatif</span>
        <span className="t-h2" style={{ color: "var(--ink)" }}>{formatNumber(ratio, 2)}</span>
      </div>
    </div>
  );
}

function Review({ values, onEdit }: { values: AssessmentValues; onEdit: (step: number) => void }) {
  return (
    <div className="col gap-16">
      {STEPS.slice(0, REVIEW_STEP).map((s, i) => (
        <div key={s.name} className="card card-pad col gap-12" style={{ boxShadow: "none" }}>
          <div className="row between">
            <h3 className="t-h3">{s.title}</h3>
            <button type="button" className="btn btn-ghost btn-sm" onClick={() => onEdit(i)}>Modifier</button>
          </div>
          <dl className="grid-2" style={{ margin: 0, gap: 8 }}>
            {s.fields(values).map((f) => (
              <div key={f.key} className="col">
                <dt className="t-xs subtle">{f.kind === "choice" && f.short ? f.short : f.label}</dt>
                <dd className="strong" style={{ margin: 0 }}>{displayValue(f, values[f.key])}</dd>
              </div>
            ))}
          </dl>
        </div>
      ))}
    </div>
  );
}
