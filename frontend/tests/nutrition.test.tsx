import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, test } from "vitest";
import NutritionPage from "@/app/(app)/nutrition/page";
import type { NutritionProfileData } from "@/lib/types";
import { apiError, assessment, planResult, renderSignedIn, type Routes } from "./helpers";

const profile: NutritionProfileData = {
  objectives: ["BALANCED"], allergyStatus: "DECLARED", allergies: ["PEANUT"], dietaryRestrictions: [], dislikedFoods: [],
  budgetLevel: "MEDIUM", budgetMad: null, cuisine: null, cookingTimeMinutes: null, mealsPerDay: 3, language: "fr",
  screening: {
    diagnosedDiabetes: "no", pregnancy: "no", kidneyDisease: "no", eatingDisorder: "no",
    hypoglycemiaRiskMedication: "no", concerningSymptoms: "no", otherMedicalCondition: "no",
  },
};

const show = (routes: Routes = {}) => renderSignedIn(<NutritionPage />, {
  "GET /api/nutrition/profile": { body: { configured: true, version: 3, updatedAt: "2026-12-20T10:00:00Z", profile } },
  "GET /api/nutrition/plans": { body: { items: [], page: 0, size: 10, totalItems: 0, totalPages: 0 } },
  "GET /api/assessments": { body: [assessment()] },
  ...routes,
});

async function generate(reply: Routes[string]) {
  const calls = show({ "POST /api/nutrition/plans": reply });
  await userEvent.selectOptions(await screen.findByLabelText("Type de résultat"), "weekly");
  await userEvent.click(screen.getByRole("button", { name: "Générer" }));
  return calls;
}

test("a plan shows its meals, the demo label and the educational notice", async () => {
  const calls = await generate({ status: 201, body: {
    ...planResult({
      saved: true,
      days: [{ day: 1, meals: [{ slot: "lunch", title: "Repas", preparation: null, ingredients: [{ foodId: "F001", label: "Lentilles", quantity: 1.5, unit: "portion" }] }] }],
    }),
    plan: { id: 4, assessmentId: 7, planType: "weekly", status: "VALID", profileVersion: 3, stale: false, syntheticDemo: true, createdAt: "2026-12-20T10:00:00Z" },
  } });

  const result = await screen.findByRole("region", { name: "Résultat nutritionnel" });
  expect(result).toHaveTextContent("Programme 7 jours");
  expect(result).toHaveTextContent("Lentilles · 1,5 portion");
  expect(result).toHaveTextContent("Programme de démonstration.");
  expect(result).toHaveTextContent("Suggestion éducative, pas un régime médical.");
  expect(result).toHaveTextContent("Enregistré dans l’historique");
  expect(calls.find((call) => call.route === "POST /api/nutrition/plans")?.body)
    .toEqual({ assessmentId: 7, planType: "weekly", profileVersion: 3 });
});

test("a referral shows the message and no meal", async () => {
  await generate({ body: planResult({ status: "REFERRED", message: "Consultez votre médecin.", reasonCodes: ["DIAGNOSED_DIABETES"] }) });

  expect(await screen.findByRole("heading", { name: "Orientation" })).toBeInTheDocument();
  expect(screen.getByRole("alert")).toHaveTextContent("Consultez votre médecin.");
  expect(screen.queryByText("Jour 1")).not.toBeInTheDocument();
  expect(screen.getByText("Non enregistré")).toBeInTheDocument();
});

test("missing allergies block the plan and say what to complete", async () => {
  await generate(apiError(422, "nutrition_allergy_status_unknown"));

  expect(await screen.findByRole("alert")).toHaveTextContent("Précisez vos allergies dans votre profil nutritionnel");
  expect(screen.queryByRole("region", { name: "Résultat nutritionnel" })).not.toBeInTheDocument();
});

test("a plan cannot be generated without a nutrition profile", async () => {
  show({ "GET /api/nutrition/profile": { body: { configured: false, version: 0, updatedAt: null, profile: null } } });

  expect(await screen.findByText("Enregistrez votre profil nutritionnel")).toBeInTheDocument();
  expect(await screen.findByRole("button", { name: "Générer" })).toBeDisabled();
});
