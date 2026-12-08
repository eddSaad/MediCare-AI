"use client";

import { useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { RequireSession } from "@/components/layout/RequireSession";
import { NutritionPlanGenerator } from "@/components/nutrition/NutritionPlanGenerator";
import { NutritionPlanHistory } from "@/components/nutrition/NutritionPlanHistory";
import { NutritionProfileForm } from "@/components/nutrition/NutritionProfileForm";
import { ErrorBanner, PageHeader, Skeleton } from "@/components/ui/states";
import { nutritionApi } from "@/lib/api";
import type { NutritionProfile } from "@/lib/types";
import { useLoad } from "@/lib/useLoad";

export default function NutritionPage() {
  return (
    <RequireSession>
      <PageHeader
        title="Nutrition"
        subtitle="Consultez vos programmes et gérez votre profil nutritionnel."
      />
      <Suspense fallback={<Skeleton height={270} count={2} />}>
        <Nutrition />
      </Suspense>
    </RequireSession>
  );
}

function Nutrition() {
  const requestedId = useSearchParams().get("assessmentId");
  const { data, error, loading, reload } = useLoad(nutritionApi.getProfile);
  const [saved, setSaved] = useState<NutritionProfile | null>(null);
  const [historyRevision, setHistoryRevision] = useState(0);

  function refreshHistory() {
    setHistoryRevision((value) => value + 1);
  }

  return (
    <>
      <NutritionPlanGenerator
        key={`generator:${requestedId ?? ""}`}
        requestedId={requestedId}
        profile={loading || error ? null : (saved ?? data)}
        onStored={refreshHistory}
      />
      <NutritionPlanHistory key={`history:${historyRevision}`} />

      <div id="profil-nutrition">
        {loading ? (
          <Skeleton height={270} count={2} />
        ) : error || !data ? (
          <div className="col gap-12">
            <ErrorBanner message="Impossible de charger votre profil nutritionnel." />
            <button
              type="button"
              className="btn btn-secondary"
              style={{ alignSelf: "flex-start" }}
              onClick={reload}
            >
              Réessayer
            </button>
          </div>
        ) : (
          <NutritionProfileForm
            initial={saved ?? data}
            onSaved={(profile) => {
              setSaved(profile);
              refreshHistory();
            }}
          />
        )}
      </div>
    </>
  );
}
