"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { Field } from "@/components/ui/fields";
import { ErrorBanner, Skeleton } from "@/components/ui/states";
import { assessmentApi, nutritionApi } from "@/lib/api";
import { formatDate } from "@/lib/format";
import { options } from "@/lib/labels";
import type { NutritionPlanResult as PlanResult, NutritionPlanType, NutritionProfile } from "@/lib/types";
import { useLoad } from "@/lib/useLoad";
import { NutritionPlanResult } from "./NutritionPlanResult";
import { generationError, PLAN_LABELS } from "./plan-labels";

export function NutritionPlanGenerator({ requestedId, profile, onStored }: {
  requestedId: string | null;
  profile: NutritionProfile | null;
  onStored: () => void;
}) {
  const assessments = useLoad(assessmentApi.list);
  const [selected, setSelected] = useState<string | null>(null);
  const [planType, setPlanType] = useState<NutritionPlanType>("advice");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [result, setResult] = useState<PlanResult | null>(null);

  const list = assessments.data ?? [];
  const chosenId = selected ?? requestedId ?? String(list[0]?.id ?? "");
  const assessment = list.find((entry) => String(entry.id) === chosenId);

  async function generate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!assessment || !profile?.configured || busy) return;
    setBusy(true);
    setError("");
    setResult(null);
    try {
      const response = await nutritionApi.generate(assessment.id, planType, profile.version);
      setResult(response);
      if (response.plan) onStored();
    } catch (failure) {
      setError(generationError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <section className="card card-pad col gap-16" aria-labelledby="nutrition-generation">
        <h2 className="t-h2" id="nutrition-generation">Générer un programme</h2>
        <p className="muted">
          Suggestion éducative à partir de votre profil nutritionnel et du bilan choisi. Ce n’est pas un régime médical.
        </p>
        {profile && !profile.configured && (
          <p><a href="#profil-nutrition">Enregistrez votre profil nutritionnel</a> pour activer la génération.</p>
        )}
        {assessments.loading ? <Skeleton height={96} /> : assessments.error ? (
          <div className="col gap-12">
            <ErrorBanner message="Impossible de charger les bilans." />
            <button className="btn btn-secondary" style={{ alignSelf: "flex-start" }} onClick={assessments.reload}>Réessayer</button>
          </div>
        ) : !list.length ? (
          <div className="col gap-12">
            <p>Aucun bilan disponible.</p>
            <Link className="btn btn-secondary" style={{ alignSelf: "flex-start" }} href="/assessment">Créer un bilan</Link>
          </div>
        ) : (
          <form className="col gap-16" onSubmit={generate} aria-busy={busy}>
            <div className="form-grid">
              <Field id="nutritionAssessment" label="Bilan">
                <select id="nutritionAssessment" className="input" value={assessment ? chosenId : ""}
                  onChange={(event) => setSelected(event.target.value)} disabled={busy}>
                  <option value="" disabled>Choisir un bilan</option>
                  {list.map(({ id, createdAt, preview }) => (
                    <option key={id} value={id}>
                      {formatDate(createdAt)}{preview ? " · Aperçu" : ""}
                    </option>
                  ))}
                </select>
              </Field>
              <Field id="nutritionPlanType" label="Type de résultat">
                <select id="nutritionPlanType" className="input" value={planType} disabled={busy}
                  onChange={(event) => setPlanType(event.target.value as NutritionPlanType)}>
                  {options(PLAN_LABELS).map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
                </select>
              </Field>
            </div>
            {!assessment && <p className="t-sm muted">Le bilan demandé est indisponible. Choisissez un bilan dans la liste.</p>}
            {assessment?.preview && (
              <p className="banner banner-warn">Ce bilan est en mode aperçu, sans vrai score. Il donne seulement des conseils généraux.</p>
            )}
            {error && <ErrorBanner message={error} />}
            <button className="btn btn-primary" style={{ alignSelf: "flex-start" }} type="submit"
              disabled={busy || !assessment || !profile?.configured}>
              {busy ? "Génération en cours…" : "Générer"}
            </button>
          </form>
        )}
      </section>
      {result && <NutritionPlanResult result={result} />}
    </>
  );
}
