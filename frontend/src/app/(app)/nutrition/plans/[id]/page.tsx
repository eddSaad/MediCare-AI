"use client";

import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useState } from "react";
import { RequireSession } from "@/components/layout/RequireSession";
import { NutritionPlanResult } from "@/components/nutrition/NutritionPlanResult";
import { ErrorBanner, Skeleton } from "@/components/ui/states";
import { ApiError, nutritionApi } from "@/lib/api";
import { useLoad } from "@/lib/useLoad";

export default function NutritionPlanPage() {
  const { id } = useParams<{ id: string }>();
  const planId = /^[1-9]\d*$/.test(id) ? Number(id) : NaN;

  return (
    <RequireSession>
      <h1 className="t-h1">Programme nutritionnel</h1>
      <Link href="/nutrition#historique-nutrition" className="btn btn-secondary" style={{ alignSelf: "flex-start" }}>
        Retour aux programmes
      </Link>
      {Number.isSafeInteger(planId) ? <PlanDetail key={planId} id={planId} /> : (
        <ErrorBanner message="Programme introuvable." />
      )}
    </RequireSession>
  );
}

function PlanDetail({ id }: { id: number }) {
  const router = useRouter();
  const { data, error, loading, reload } = useLoad(() => nutritionApi.getPlan(id));
  const [deleting, setDeleting] = useState(false);
  const [failure, setFailure] = useState("");

  async function remove() {
    if (deleting || !window.confirm("Supprimer définitivement ce programme de votre historique ?")) return;
    setDeleting(true);
    setFailure("");
    try {
      await nutritionApi.deletePlan(id);
      router.replace("/nutrition#historique-nutrition");
    } catch (error) {
      setFailure(error instanceof ApiError && error.status === 404
        ? "Le programme n’est plus disponible." : "Impossible de supprimer le programme.");
      setDeleting(false);
    }
  }

  if (loading) return <Skeleton height={200} />;
  if (error instanceof ApiError && error.status === 404) return <ErrorBanner message="Programme introuvable." />;
  if (error || !data) return (
    <div className="col gap-12">
      <ErrorBanner message="Impossible de charger le programme." />
      <button className="btn btn-secondary" style={{ alignSelf: "flex-start" }} onClick={reload}>Réessayer</button>
    </div>
  );
  return (
    <>
      <NutritionPlanResult result={data} />
      {failure && <ErrorBanner message={failure} />}
      <button type="button" className="btn btn-danger-outline" style={{ alignSelf: "flex-start" }}
        disabled={deleting} onClick={remove}>{deleting ? "Suppression…" : "Supprimer le programme"}</button>
    </>
  );
}
