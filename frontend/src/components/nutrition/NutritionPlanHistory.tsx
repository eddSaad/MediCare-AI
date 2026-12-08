"use client";

import Link from "next/link";
import { useState } from "react";
import { ErrorBanner, Skeleton } from "@/components/ui/states";
import { nutritionApi } from "@/lib/api";
import { formatDate } from "@/lib/format";
import { useLoad } from "@/lib/useLoad";
import { PLAN_LABELS } from "./plan-labels";

export function NutritionPlanHistory() {
  const [page, setPage] = useState(0);

  return (
    <section className="card card-pad col gap-16" id="historique-nutrition" aria-labelledby="nutrition-history">
      <h2 className="t-h2" id="nutrition-history">Historique des programmes</h2>
      <HistoryPage key={page} page={page} onPageChange={setPage} />
    </section>
  );
}

function HistoryPage({ page, onPageChange }: { page: number; onPageChange: (page: number) => void }) {
  const { data, error, loading, reload } = useLoad(() => nutritionApi.listPlans(page));

  if (loading) return <Skeleton height={80} />;
  if (error || !data) return (
    <div className="col gap-12">
      <ErrorBanner message="Impossible de charger l’historique des programmes." />
      <button type="button" className="btn btn-secondary" style={{ alignSelf: "flex-start" }} onClick={reload}>Réessayer</button>
    </div>
  );

  return (
    <>
      {!data.items.length && <p className="muted">Aucun programme enregistré sur cette page.</p>}
      {!!data.items.length && (
        <ul className="col gap-12" style={{ margin: 0, padding: 0, listStyle: "none" }}>
          {data.items.map(({ id, planType, createdAt, stale, syntheticDemo }) => (
            <li key={id} className="card card-pad row-wrap between gap-12">
              <div className="col gap-4">
                <Link className="strong" href={`/nutrition/plans/${id}`}>{PLAN_LABELS[planType]}</Link>
                <span className="t-sm muted">{formatDate(createdAt)}{syntheticDemo ? " · Démonstration" : ""}</span>
                {stale && <span className="t-sm muted">Profil modifié depuis la création</span>}
              </div>
            </li>
          ))}
        </ul>
      )}
      {(data.totalPages > 1 || page > 0) && (
        <nav className="row-wrap gap-12" aria-label="Pagination des programmes">
          <button type="button" className="btn btn-secondary" disabled={page === 0} onClick={() => onPageChange(page - 1)}>
            Précédent
          </button>
          <span className="t-sm muted">Page {page + 1}</span>
          <button type="button" className="btn btn-secondary" disabled={page + 1 >= data.totalPages}
            onClick={() => onPageChange(page + 1)}>
            Suivant
          </button>
        </nav>
      )}
    </>
  );
}
