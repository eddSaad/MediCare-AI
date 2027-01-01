import { Info } from "lucide-react";
import { formatDate } from "@/lib/format";
import type { NutritionPlanResult as PlanResult } from "@/lib/types";
import { MEAL_LABELS, PLAN_LABELS } from "./plan-labels";

export function NutritionPlanResult({ result }: { result: PlanResult }) {
  const { recommendation, plan, provenance } = result;
  const {
    status, planType, syntheticDemo, profileUsed, recommendations, warnings, sourceIds, reasonCodes, message, days,
  } = recommendation;
  const title = status === "REFERRED" ? "Orientation"
    : status === "GENERAL_ONLY" ? "Conseils généraux" : PLAN_LABELS[planType];

  return (
    <section className="card card-pad col gap-16" aria-label="Résultat nutritionnel">
      <div className="row-wrap between">
        <h2 className="t-h2">{title}</h2>
        <span className="t-sm muted">{plan ? "Enregistré dans l’historique" : "Non enregistré"}</span>
      </div>
      {syntheticDemo && (
        <div className="banner banner-warn">
          <Info size={20} aria-hidden="true" />
          {profileUsed ? (
            <span>
              <strong>Programme de démonstration.</strong> Il exclut vos allergènes déclarés, mais les repas sont assemblés
              automatiquement, sans IA.
            </span>
          ) : (
            <span>
              <strong>Ancienne démonstration.</strong> Ce programme vient d’un profil fictif. Il ne tient pas compte de vos
              allergies : ne le suivez pas.
            </span>
          )}
        </div>
      )}
      <div className="banner">
        <Info size={20} aria-hidden="true" />
        <span>
          <strong>Suggestion éducative, pas un régime médical.</strong> Demandez l’avis d’un professionnel de santé avant de
          changer votre alimentation.
        </span>
      </div>
      {plan?.stale && (
        <p className="banner banner-warn">Le profil a changé depuis la création de ce programme.</p>
      )}
      {status === "REFERRED" && (
        <p className="banner banner-warn" role="alert">{message || "Demandez l’avis d’un professionnel de santé."}</p>
      )}
      {status === "GENERAL_ONLY" && message && <p className="banner banner-warn" role="alert">{message}</p>}
      {status === "GENERAL_ONLY" && (
        <ul>
          {recommendations?.map((item, index) => <li key={index}>{item}</li>)}
        </ul>
      )}
      {status === "VALID" && days.map(({ day, meals }) => (
        <details key={day} className="card card-pad" open={day === 1}>
          <summary className="strong" style={{ cursor: "pointer" }}>Jour {day}</summary>
          <div className="grid-2 gap-16" style={{ marginTop: 12 }}>
            {meals.map(({ slot, title, ingredients, preparation }) => (
              <div key={slot} className="col gap-4">
                <span className="t-xs muted">{MEAL_LABELS[slot] ?? slot}</span>
                <h3 className="t-h3">{title}</h3>
                <ul style={{ marginBlock: 4, paddingInlineStart: 20 }}>
                  {ingredients.map(({ foodId, label, quantity, unit }, index) => (
                    <li key={`${foodId}-${index}`}>
                      {label} · {quantity.toLocaleString("fr-FR")} {unit}
                    </li>
                  ))}
                </ul>
                {preparation && <p className="t-sm muted">{preparation}</p>}
              </div>
            ))}
          </div>
        </details>
      ))}
      {!!warnings?.length && (
        <div>
          <h3 className="t-h3">Points de vigilance</h3>
          <ul>{warnings.map((warning, index) => <li key={index}>{warning}</li>)}</ul>
        </div>
      )}
      <details>
        <summary className="strong" style={{ cursor: "pointer" }}>Provenance et sources</summary>
        <dl className="col gap-4 t-sm muted">
          <div><dt className="strong">Généré le</dt><dd>{formatDate(provenance.generatedAt)}</dd></div>
          <div><dt className="strong">Moteur</dt><dd>{recommendation.provider}{provenance.model ? ` · ${provenance.model}` : ""}</dd></div>
          {provenance.rulesVersion && <div><dt className="strong">Version des règles</dt><dd>{provenance.rulesVersion}</dd></div>}
          {plan && <div><dt className="strong">Version du profil à la création</dt><dd>{plan.profileVersion}</dd></div>}
          {!!sourceIds?.length && <div><dt className="strong">Références des sources</dt><dd style={{ overflowWrap: "anywhere" }}>{sourceIds.join(", ")}</dd></div>}
          {!!reasonCodes?.length && <div><dt className="strong">Codes de décision</dt><dd style={{ overflowWrap: "anywhere" }}>{reasonCodes.join(", ")}</dd></div>}
        </dl>
      </details>
    </section>
  );
}
