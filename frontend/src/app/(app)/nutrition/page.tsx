"use client";

import { RequireSession } from "@/components/layout/RequireSession";
import { NutritionProfileForm } from "@/components/nutrition/NutritionProfileForm";
import { ErrorBanner, PageHeader, Skeleton } from "@/components/ui/states";
import { nutritionApi } from "@/lib/api";
import { useLoad } from "@/lib/useLoad";

export default function NutritionPage() {
  return (
    <RequireSession>
      <Nutrition />
    </RequireSession>
  );
}

function Nutrition() {
  const { data, error, loading, reload } = useLoad(nutritionApi.getProfile);

  return (
    <>
      <PageHeader title="Nutrition" subtitle="Configurez vos objectifs, vos préférences et vos informations de sécurité." />
      {loading ? <Skeleton height={270} count={2} /> : error || !data ? (
        <div className="col gap-12">
          <ErrorBanner message="Impossible de charger votre profil nutritionnel." />
          <button type="button" className="btn btn-secondary" style={{ alignSelf: "flex-start" }} onClick={reload}>
            Réessayer
          </button>
        </div>
      ) : <NutritionProfileForm initial={data} />}
    </>
  );
}
