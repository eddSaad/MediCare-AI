"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { ClipboardList, GitCompare, Plus } from "lucide-react";
import { DiabetesRangeBadge } from "@/components/ui/DiabetesRangeAlert";
import { RiskBadge } from "@/components/ui/RiskBadge";
import { Sparkline } from "@/components/ui/Sparkline";
import { Disclaimer } from "@/components/ui/Disclaimer";
import { EmptyState, ErrorBanner, PageHeader, Skeleton } from "@/components/ui/states";
import { assessmentApi, healthRecordApi } from "@/lib/api";
import { REVIEW_STEP, STEPS, displayValue } from "@/lib/assessment";
import { formatDate, formatMonth, formatNumber, formatScore } from "@/lib/format";
import { RISK_LABELS } from "@/lib/labels";
import { useLoad } from "@/lib/useLoad";
import type { Assessment, HealthRecord } from "@/lib/types";
import { RequireSession } from "@/components/layout/RequireSession";

type Tab = "list" | "measures" | "compare";

const TABS: { id: Tab; label: string }[] = [
  { id: "list", label: "Évaluations" },
  { id: "measures", label: "Mesures" },
  { id: "compare", label: "Comparaison" },
];

const UNIT_PER_WEEK = { DAY: 7, WEEK: 1, MONTH: 12 / 52, YEAR: 1 / 52 };

/** Vigorous activity minutes per week, same definition as the model (vig_min2). */
function weeklyActivity(r: HealthRecord) {
  if (!r.vigorousActivityFrequency) return 0;
  if (!r.vigorousActivityUnit || !r.vigorousActivityMinutes) return null;
  return r.vigorousActivityFrequency * UNIT_PER_WEEK[r.vigorousActivityUnit] * r.vigorousActivityMinutes;
}

const CHARTS: { label: string; unit: string; digits?: number; pick: (r: HealthRecord) => number | null }[] = [
  { label: "Poids", unit: "kg", pick: (r) => r.weightKg },
  { label: "IMC", unit: "kg/m²", pick: (r) => r.bmi },
  { label: "Tour de taille", unit: "cm", pick: (r) => r.waistCm },
  { label: "Tour de hanches", unit: "cm", pick: (r) => r.hipCm },
  { label: "Rapport taille / hanches", unit: "", digits: 2, pick: (r) => r.waistToHipRatio },
  { label: "Taille", unit: "cm", pick: (r) => r.heightCm },
  { label: "Sommeil", unit: "h", pick: (r) => r.sleepHours },
  { label: "Activité intense", unit: "min/sem.", digits: 0, pick: weeklyActivity },
  { label: "HbA1c", unit: "%", pick: (r) => r.hba1c },
  { label: "Glycémie à jeun", unit: "mg/dL", digits: 0, pick: (r) => r.fastingGlucose },
];

export default function HistoryPage() {
  // useSearchParams needs a Suspense boundary
  return (
    <RequireSession>
      <Suspense fallback={<Skeleton height={200} count={2} />}>
        <History />
      </Suspense>
    </RequireSession>
  );
}

function History() {
  const router = useRouter();
  const params = useSearchParams();
  // "?compare=12,15" opens the comparison of two assessments
  const initialPair = params.get("compare")?.split(",").map(Number).filter(Boolean) ?? [];
  const [tab, setTab] = useState<Tab>(initialPair.length === 2 ? "compare" : "list");
  const [selected, setSelected] = useState<number[]>(initialPair);
  const { data, error, loading } = useLoad(() => Promise.all([assessmentApi.list(), healthRecordApi.list()]));

  if (loading) return <Skeleton height={200} count={2} />;
  if (error || !data) return <ErrorBanner message="Impossible de charger l’historique." />;

  const [assessments, records] = data;
  const since = records.length ? formatMonth(records[records.length - 1].recordedAt) : null;

  const toggle = (id: number) =>
    setSelected((s) => (s.includes(id) ? s.filter((x) => x !== id) : [...s, id].slice(-2)));

  return (
    <>
      <PageHeader
        title="Historique"
        subtitle={since ? `${assessments.length} évaluation(s) · ${records.length} dossier(s) de mesures depuis ${since}` : undefined}
        actions={<Link href="/assessment" className="btn btn-primary"><Plus size={18} aria-hidden="true" /> Nouvelle évaluation</Link>}
      />

      {assessments.length === 0 ? (
        <section className="card">
          <EmptyState
            icon={<ClipboardList size={28} />}
            title="Pas encore d’historique"
            text="Vos évaluations et vos courbes apparaîtront ici après votre première évaluation."
            action={<Link href="/assessment" className="btn btn-primary">Commencer</Link>}
          />
        </section>
      ) : (
        <>
          <div className="tabs" role="tablist">
            {TABS.map((t) => (
              <button key={t.id} type="button" role="tab" aria-selected={tab === t.id} className={`tab ${tab === t.id ? "on" : ""}`} onClick={() => setTab(t.id)}>
                {t.label}
              </button>
            ))}
          </div>

          {tab === "list" && (
            <AssessmentList
              assessments={assessments}
              selected={selected}
              onToggle={toggle}
              onOpen={(id) => router.push(`/assessments/${id}`)}
              onCompare={() => setTab("compare")}
            />
          )}
          {tab === "measures" && <Measures records={records} />}
          {tab === "compare" && <Comparison assessments={assessments} selected={selected} onSelect={setSelected} />}
        </>
      )}
    </>
  );
}

function AssessmentList({ assessments, selected, onToggle, onOpen, onCompare }: {
  assessments: Assessment[];
  selected: number[];
  onToggle: (id: number) => void;
  onOpen: (id: number) => void;
  onCompare: () => void;
}) {
  return (
    <div className="col gap-16">
      <div className="row-wrap between">
        <p className="t-sm muted">Sélectionnez deux évaluations pour les comparer.</p>
        <button type="button" className="btn btn-secondary" disabled={selected.length !== 2} onClick={onCompare}>
          <GitCompare size={18} aria-hidden="true" /> Comparer ({selected.length}/2)
        </button>
      </div>
      <div className="table-box">
        <table className="table">
          <thead>
            <tr>
              <th scope="col">Sélection</th>
              <th scope="col">Date</th>
              <th scope="col">Niveau de risque</th>
              <th scope="col" className="num">Score de risque</th>
              <th scope="col">Modèle · version</th>
              <th scope="col"><span className="sr-only">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            {assessments.map((a) => (
              <tr key={a.id}>
                <td>
                  <input type="checkbox" aria-label={`Sélectionner l’évaluation du ${formatDate(a.createdAt)}`} checked={selected.includes(a.id)} onChange={() => onToggle(a.id)} style={{ width: 18, height: 18, accentColor: "var(--primary)" }} />
                </td>
                <td className="strong">{formatDate(a.createdAt)}</td>
                <td>
                  <span className="row gap-8">
                    <RiskBadge label={a.riskLabel} preview={a.preview} />
                    <DiabetesRangeBadge assessment={a} />
                  </span>
                </td>
                <td className="num strong">{formatScore(a.probability)}</td>
                <td className="muted">{a.modelName} · {a.modelVersion}</td>
                <td><button type="button" className="btn btn-ghost btn-sm" onClick={() => onOpen(a.id)}>Voir le détail</button></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function Measures({ records }: { records: HealthRecord[] }) {
  const chronological = [...records].reverse();
  return (
    <div className="col gap-24">
      <div className="grid-3">
        {CHARTS.map((chart) => {
          const values = chronological.map(chart.pick).filter((v): v is number => v !== null);
          if (!values.length) return null;
          return (
            <div key={chart.label} className="card card-pad col gap-8">
              <div className="row between">
                <span className="strong">{chart.label}</span>
                <span className="t-xs subtle">{chart.unit}</span>
              </div>
              <span className="t-h2">{formatNumber(values[values.length - 1], chart.digits ?? 1)}</span>
              <Sparkline values={values} height={64} label={`Évolution ${chart.label}`} />
              <span className="t-xs subtle">
                min {formatNumber(Math.min(...values), chart.digits ?? 1)} · max {formatNumber(Math.max(...values), chart.digits ?? 1)}
              </span>
            </div>
          );
        })}
      </div>

      <section className="col gap-12">
        <h2 className="t-h2">Dossiers de mesures</h2>
        <div className="table-box">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">Date</th>
                <th scope="col" className="num">Taille</th>
                <th scope="col" className="num">Poids</th>
                <th scope="col" className="num">IMC</th>
                <th scope="col" className="num">Tour de taille</th>
                <th scope="col" className="num">Tour de hanches</th>
                <th scope="col" className="num">Taille / hanches</th>
                <th scope="col" className="num">Sommeil</th>
                <th scope="col" className="num">Activité intense</th>
              </tr>
            </thead>
            <tbody>
              {records.map((r) => (
                <tr key={r.id}>
                  <td className="strong">{formatDate(r.recordedAt)}</td>
                  <td className="num">{formatNumber(r.heightCm)} cm</td>
                  <td className="num">{formatNumber(r.weightKg)} kg</td>
                  <td className="num">{formatNumber(r.bmi)}</td>
                  <td className="num">{formatNumber(r.waistCm)} cm</td>
                  <td className="num">{formatNumber(r.hipCm)} cm</td>
                  <td className="num">{formatNumber(r.waistToHipRatio, 2)}</td>
                  <td className="num">{formatNumber(r.sleepHours)} h</td>
                  <td className="num">{formatNumber(weeklyActivity(r), 0)} min/sem.</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}

function Comparison({ assessments, selected, onSelect }: { assessments: Assessment[]; selected: number[]; onSelect: (ids: number[]) => void }) {
  const [onlyChanges, setOnlyChanges] = useState(false);
  // Default: the two most recent assessments, older on the left
  const [idA, idB] = selected.length === 2 ? [...selected].sort((x, y) => x - y) : [assessments[1]?.id, assessments[0]?.id];
  const a = assessments.find((x) => x.id === idA);
  const b = assessments.find((x) => x.id === idB);

  if (!a || !b) {
    return <p className="muted">Il faut au moins deux évaluations pour comparer.</p>;
  }

  const rows = STEPS.slice(0, REVIEW_STEP).flatMap((step) =>
    [...new Set([...step.fields(a.healthRecord), ...step.fields(b.healthRecord)])].map((field) => {
      const before = a.healthRecord[field.key];
      const after = b.healthRecord[field.key];
      const delta = field.kind === "number" && typeof before === "number" && typeof after === "number" && before !== after
        ? `${after > before ? "+" : "−"}${formatNumber(Math.abs(after - before))} ${field.unit}`
        : null;
      return { field, before, after, changed: before !== after, delta };
    }),
  );
  const changedCount = rows.filter((r) => r.changed).length;
  const diff = Math.round((b.probability - a.probability) * 100);

  const picker = (value: number, index: 0 | 1) => (
    <select
      className="select"
      aria-label={index === 0 ? "Évaluation de référence" : "Évaluation comparée"}
      value={value}
      onChange={(e) => onSelect(index === 0 ? [Number(e.target.value), b.id] : [a.id, Number(e.target.value)])}
    >
      {assessments.map((x) => <option key={x.id} value={x.id}>{formatDate(x.createdAt)}</option>)}
    </select>
  );

  return (
    <div className="col gap-24">
      <div className="grid-2">
        {[a, b].map((x, i) => (
          <div key={i} className="card card-pad col gap-12">
            {picker(x.id, i as 0 | 1)}
            <div className="row between">
              <span className="t-num">{formatScore(x.probability)}</span>
              <RiskBadge label={x.riskLabel} preview={x.preview} />
            </div>
            <DiabetesRangeBadge assessment={x} />
            <span className="t-xs subtle">Modèle {x.modelName} · {x.modelVersion}</span>
          </div>
        ))}
      </div>

      <p className="banner">
        Score de risque : {diff === 0 ? "identique" : `${diff > 0 ? "+" : "−"}${Math.abs(diff)} points`}
        {!a.preview && !b.preview && a.riskLabel !== b.riskLabel && ` (${RISK_LABELS[a.riskLabel]} → ${RISK_LABELS[b.riskLabel]})`}.
        {" "}{changedCount} donnée(s) ont changé entre les deux évaluations.
      </p>

      <section className="col gap-12">
        <div className="row-wrap between">
          <h2 className="t-h2">Ce qui a changé</h2>
          <label className="checkbox">
            <input type="checkbox" checked={onlyChanges} onChange={(e) => setOnlyChanges(e.target.checked)} />
            Afficher uniquement les changements
          </label>
        </div>
        <div className="table-box">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">Donnée</th>
                <th scope="col">{formatDate(a.createdAt)}</th>
                <th scope="col">{formatDate(b.createdAt)}</th>
                <th scope="col">Évolution</th>
              </tr>
            </thead>
            <tbody>
              {rows.filter((r) => !onlyChanges || r.changed).map(({ field, before, after, changed, delta }) => (
                <tr key={field.key}>
                  <td className="muted">{field.kind === "choice" && field.short ? field.short : field.label}</td>
                  <td>{displayValue(field, before)}</td>
                  <td className={changed ? "strong" : ""}>{displayValue(field, after)}</td>
                  <td>{changed ? <span className="badge badge-upd">{delta ?? "Modifié"}</span> : <span className="t-sm subtle">Identique</span>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
      <Disclaimer />
    </div>
  );
}

