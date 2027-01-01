"use client";

import Link from "next/link";
import { ClipboardList, FlaskConical, Plus, UserRound } from "lucide-react";
import { useAuth } from "@/context/AuthContext";
import { DiabetesRangeAlert, DiabetesRangeBadge } from "@/components/ui/DiabetesRangeAlert";
import { RiskBadge } from "@/components/ui/RiskBadge";
import { RiskGauge } from "@/components/ui/RiskGauge";
import { Disclaimer } from "@/components/ui/Disclaimer";
import { TrendCard } from "@/components/ui/TrendCard";
import { EmptyState, ErrorBanner, Skeleton } from "@/components/ui/states";
import { assessmentApi, healthRecordApi, labTestApi } from "@/lib/api";
import { formatDate, formatNumber, formatScore } from "@/lib/format";
import { LAB_TEST_LABELS, PROFILE_FIELD_LABELS } from "@/lib/labels";
import { useLoad } from "@/lib/useLoad";
import type { HealthRecord } from "@/lib/types";
import { RequireSession } from "@/components/layout/RequireSession";

// Measurements followed on the dashboard
const TRENDS: { label: string; unit: string; pick: (r: HealthRecord) => number | null }[] = [
  { label: "Poids", unit: "kg", pick: (r) => r.weightKg },
  { label: "IMC", unit: "kg/m²", pick: (r) => r.bmi },
  { label: "Tour de taille", unit: "cm", pick: (r) => r.waistCm },
  { label: "HbA1c", unit: "%", pick: (r) => r.hba1c },
  { label: "Glycémie à jeun", unit: "mg/dL", pick: (r) => r.fastingGlucose },
];

export default function DashboardPage() {
  return (
    <RequireSession>
      <Dashboard />
    </RequireSession>
  );
}

function Dashboard() {
  const { profile } = useAuth();
  const { data, error, loading } = useLoad(() =>
    Promise.all([assessmentApi.list(), healthRecordApi.list(), labTestApi.list()]),
  );

  if (loading) return <Skeleton height={160} count={3} />;
  if (error || !data) return <ErrorBanner message="Impossible de charger le tableau de bord." />;

  const [assessments, records, labTests] = data;
  const latest = assessments[0];
  const chronological = [...records].reverse();

  return (
    <>
      <div className="row-wrap between">
        <div className="col gap-4">
          <h1 className="t-h1">Bonjour{profile?.firstName ? ` ${profile.firstName}` : ""}</h1>
          <p className="muted">
            {latest ? `Dernière évaluation le ${formatDate(latest.createdAt)}.` : "Bienvenue sur MediCare AI."}
          </p>
        </div>
        <Link href="/assessment" className="btn btn-primary btn-lg"><Plus size={20} aria-hidden="true" /> Nouvelle évaluation</Link>
      </div>

      {profile && profile.completionPercent < 100 && (
        <div className="card card-pad row-wrap between">
          <div className="row gap-16 grow">
            <span className="empty-ico" style={{ width: 48, height: 48 }}><UserRound size={22} aria-hidden="true" /></span>
            <div className="col gap-4 grow">
              <h2 className="t-h3">Complétez votre profil</h2>
              <p className="t-sm muted">
                Il manque : {profile.missingFields.map((f) => PROFILE_FIELD_LABELS[f]).join(", ")}. Un profil complet préremplit vos évaluations.
              </p>
              <div className="progress" style={{ maxWidth: 320 }}><span style={{ width: `${profile.completionPercent}%` }} /></div>
            </div>
          </div>
          <Link href="/profile" className="btn btn-secondary">Compléter mon profil ({profile.completionPercent} %)</Link>
        </div>
      )}

      {latest ? (
        <div className="grid-2">
          <section className="card card-pad col gap-16">
            <div className="card-head" style={{ marginBottom: 0 }}>
              <h2 className="t-h3">Dernier résultat</h2>
              <span className="t-sm subtle">{formatDate(latest.createdAt)}</span>
            </div>
            <div className="row-wrap gap-24">
              <RiskGauge probability={latest.probability} label={latest.riskLabel} preview={latest.preview} />
              <div className="col gap-8">
                <RiskBadge label={latest.riskLabel} preview={latest.preview} />
                <span className="t-sm muted">Score de risque</span>
                <span className="t-xs subtle">Modèle {latest.modelName} · version {latest.modelVersion}</span>
                {latest.preview && <span className="badge badge-neutral">Modèle en aperçu</span>}
              </div>
            </div>
            <DiabetesRangeAlert assessment={latest} />
            <Disclaimer />
            <Link href={`/assessments/${latest.id}`} className="btn btn-secondary" style={{ alignSelf: "flex-start" }}>Voir le détail</Link>
          </section>

          <section className="card card-pad col gap-12">
            <div className="card-head" style={{ marginBottom: 0 }}>
              <h2 className="t-h3">Évaluations récentes</h2>
              <Link href="/history" className="t-sm">Tout voir</Link>
            </div>
            {assessments.slice(0, 4).map((a) => (
              <Link key={a.id} href={`/assessments/${a.id}`} className="row between" style={{ color: "inherit", textDecoration: "none", padding: "8px 0", borderBottom: "1px solid var(--border)" }}>
                <span className="col">
                  <span className="strong">{formatDate(a.createdAt)}</span>
                  <span className="t-xs subtle">{a.preview ? "Modèle en aperçu" : `Modèle v${a.modelVersion}`}</span>
                  <span><DiabetesRangeBadge assessment={a} /></span>
                </span>
                <span className="row gap-8">
                  <span className="strong">{formatScore(a.probability)}</span>
                  <RiskBadge label={a.riskLabel} preview={a.preview} />
                </span>
              </Link>
            ))}
          </section>
        </div>
      ) : (
        <section className="card">
          <EmptyState
            icon={<ClipboardList size={28} />}
            title="Aucune évaluation pour l’instant"
            text="Faites votre première évaluation pour obtenir une estimation et commencer à suivre vos mesures."
            action={<Link href="/assessment" className="btn btn-primary">Commencer ma première évaluation</Link>}
          />
        </section>
      )}

      <section className="col gap-12">
        <div className="row between">
          <h2 className="t-h2">Évolution</h2>
          {records.length > 0 && <Link href="/history" className="t-sm">Toutes les mesures</Link>}
        </div>
        {records.length ? (
          <div className="grid-5">
            {TRENDS.map((t) => (
              <TrendCard key={t.label} label={t.label} unit={t.unit} values={chronological.map(t.pick).filter((v): v is number => v !== null)} />
            ))}
          </div>
        ) : (
          <p className="muted">Vos courbes apparaîtront après votre première évaluation.</p>
        )}
      </section>

      <section className="card card-pad col gap-12">
        <div className="card-head" style={{ marginBottom: 0 }}>
          <h2 className="t-h3">Analyses récentes</h2>
          <Link href="/lab-tests" className="btn btn-secondary btn-sm"><Plus size={16} aria-hidden="true" /> Ajouter</Link>
        </div>
        {labTests.length ? (
          labTests.slice(0, 4).map((t) => (
            <div key={t.id} className="row between" style={{ padding: "8px 0", borderBottom: "1px solid var(--border)" }}>
              <span className="col">
                <span className="strong">{LAB_TEST_LABELS[t.type]}</span>
                <span className="t-xs subtle">{formatDate(t.takenOn)}</span>
              </span>
              <span className="strong">{formatNumber(t.value)} <span className="t-xs subtle">{t.unit}</span></span>
            </div>
          ))
        ) : (
          <div className="row gap-12 muted t-sm">
            <FlaskConical size={20} aria-hidden="true" />
            Aucune analyse enregistrée. Ajoutez votre HbA1c ou votre glycémie à jeun pour préremplir l’évaluation.
          </div>
        )}
      </section>
    </>
  );
}
