"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { Info } from "lucide-react";
import { DiabetesRangeAlert } from "@/components/ui/DiabetesRangeAlert";
import { RiskBadge } from "@/components/ui/RiskBadge";
import { RiskGauge } from "@/components/ui/RiskGauge";
import { Disclaimer } from "@/components/ui/Disclaimer";
import { ErrorBanner, Skeleton } from "@/components/ui/states";
import { RecordSummary } from "@/components/history/RecordSummary";
import { assessmentApi } from "@/lib/api";
import { formatDate, formatScore } from "@/lib/format";
import { RISK_LABELS } from "@/lib/labels";
import { useLoad } from "@/lib/useLoad";
import { RequireSession } from "@/components/layout/RequireSession";

/** Result of one assessment, with the previous one for comparison. */
export default function ResultPage() {
  return (
    <RequireSession>
      <Result />
    </RequireSession>
  );
}

function Result() {
  const { id } = useParams<{ id: string }>();
  const { data, error, loading } = useLoad(() => Promise.all([assessmentApi.get(id), assessmentApi.list()]));

  if (loading) return <Skeleton height={200} count={2} />;
  if (error || !data) return <ErrorBanner message="Évaluation introuvable." />;

  const [assessment, all] = data;
  const index = all.findIndex((a) => a.id === assessment.id);
  const previous = index >= 0 ? all[index + 1] : undefined;

  return (
    <>
      <div className="col gap-4">
        <h1 className="t-h1">Résultat de l’évaluation</h1>
        <p className="muted">{formatDate(assessment.createdAt)}</p>
      </div>

      {assessment.preview && (
        <div className="banner banner-warn">
          <Info size={20} aria-hidden="true" />
          <span>
            <strong>Modèle en mode aperçu.</strong> Le modèle actuellement branché est statique et renvoie toujours 0. Ce
            résultat ne reflète pas encore votre risque. Vos mesures sont bien enregistrées.
          </span>
        </div>
      )}

      <section className="card card-pad row-wrap gap-24" style={{ alignItems: "center" }}>
        <div className="col gap-8" style={{ alignItems: "center" }}>
          <RiskGauge probability={assessment.probability} label={assessment.riskLabel} preview={assessment.preview} />
          <span className="t-sm muted">score de risque</span>
        </div>
        <dl className="grid-2 grow" style={{ margin: 0, gap: 16 }}>
          <div className="col gap-4">
            <dt className="t-label">Niveau de risque</dt>
            <dd style={{ margin: 0 }}><RiskBadge label={assessment.riskLabel} preview={assessment.preview} /></dd>
          </div>
          <div className="col gap-4">
            <dt className="t-label">Date</dt>
            <dd className="strong" style={{ margin: 0 }}>{formatDate(assessment.createdAt)}</dd>
          </div>
          <div className="col gap-4">
            <dt className="t-label">Modèle</dt>
            <dd className="strong" style={{ margin: 0 }}>{assessment.modelName} · version {assessment.modelVersion}</dd>
          </div>
          <div className="col gap-4">
            <dt className="t-label">Référence</dt>
            <dd className="t-xs subtle" style={{ margin: 0, wordBreak: "break-all" }}>{assessment.predictionId}</dd>
          </div>
          {previous && (
            <div className="col gap-4 full">
              <dt className="t-label">Précédent ({formatDate(previous.createdAt)})</dt>
              <dd className="strong" style={{ margin: 0 }}>
                {formatScore(previous.probability)} · {previous.preview ? "Aperçu" : RISK_LABELS[previous.riskLabel]}
              </dd>
            </div>
          )}
        </dl>
        <DiabetesRangeAlert assessment={assessment} />
      </section>

      <Disclaimer />

      <div className="row-wrap">
        {previous && <Link href={`/history?compare=${previous.id},${assessment.id}`} className="btn btn-primary">Comparer avec le résultat précédent</Link>}
        <Link href={`/nutrition?assessmentId=${assessment.id}`} className="btn btn-primary">Ouvrir Nutrition</Link>
        <Link href="/history" className="btn btn-secondary">Voir l’historique</Link>
        <Link href="/dashboard" className="btn btn-ghost">Retour au tableau de bord</Link>
      </div>

      <section className="card card-pad col gap-16">
        <div className="col gap-4">
          <h2 className="t-h2">Données saisies</h2>
          <p className="t-sm muted">Dossier de mesures du {formatDate(assessment.healthRecord.recordedAt)}</p>
          <p className="t-sm muted">
            Le score utilise l’âge, le sexe, le niveau d’études, l’IMC, le rapport taille / hanches, la tension et le
            cholestérol élevés. Les autres réponses ne changent pas le score.
          </p>
        </div>
        <RecordSummary record={assessment.healthRecord} />
      </section>
    </>
  );
}
