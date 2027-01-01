import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, test } from "vitest";
import AssessmentPage from "@/app/(app)/assessment/page";
import ResultPage from "@/app/(app)/assessments/[id]/page";
import type { AssessmentValues } from "@/lib/types";
import { apiError, assessment, navigation, renderSignedIn, router, type Routes } from "./helpers";

// The 18 answers, without the values computed by the backend
const filled = Object.fromEntries(Object.entries(assessment().healthRecord)
  .filter(([key]) => !["id", "recordedAt", "bmi", "waistToHipRatio"].includes(key))) as unknown as AssessmentValues;
const empty = Object.fromEntries(Object.keys(filled).map((key) => [key, null])) as AssessmentValues;

const prefill = (values: Partial<AssessmentValues>, lastRecordAt: string | null = null) => ({
  "GET /api/assessments/prefill": { body: { values: { ...empty, ...values }, lastRecordAt, hba1cTakenOn: null, fastingGlucoseTakenOn: null } },
});
const press = (name: string | RegExp) => userEvent.click(screen.getByRole("button", { name }));

async function analyze(routes: Routes) {
  const calls = renderSignedIn(<AssessmentPage />, { ...prefill(filled, "2026-12-20T10:00:00Z"), ...routes });
  await screen.findByText("Nouvelle évaluation");
  await press(/Revue$/);
  await press("Analyser");
  return calls;
}

test("required and out of range answers stop the form", async () => {
  renderSignedIn(<AssessmentPage />, prefill({}));
  await screen.findByText("Nouvelle évaluation");

  await press("Continuer");
  expect(screen.getByRole("alert")).toHaveTextContent("Corrigez 3 champ(s) avant de continuer.");
  expect(screen.getAllByText("Ce champ est obligatoire.")).toHaveLength(3);

  await userEvent.type(screen.getByLabelText("Âge"), "17");
  expect(screen.getByText("L’évaluation est disponible de 18 à 80 ans.")).toBeInTheDocument();

  await userEvent.clear(screen.getByLabelText("Âge"));
  await userEvent.type(screen.getByLabelText("Âge"), "43");
  await userEvent.click(screen.getByRole("radio", { name: "Homme" }));
  await userEvent.click(screen.getByRole("radio", { name: "Baccalauréat" }));
  await press("Continuer");
  expect(screen.getByText("Étape 2 sur 6 · Corps")).toBeInTheDocument();
});

test("a complete form is sent and opens the result", async () => {
  const calls = await analyze({ "POST /api/assessments": { status: 201, body: assessment() } });

  await waitFor(() => expect(router.push).toHaveBeenCalledWith("/assessments/7"));
  expect(calls.at(-1)?.body).toEqual(filled);
});

test("a backend validation error returns to the step of the field", async () => {
  await analyze({ "POST /api/assessments": apiError(422, "validation_error", [{ field: "waistCm", rule: "max", message: "Valeur refusée" }]) });

  expect(await screen.findByText("Étape 2 sur 6 · Corps")).toBeInTheDocument();
  expect(screen.getByText("Valeur refusée")).toBeInTheDocument();
  expect(router.push).not.toHaveBeenCalled();
});

test("a stopped model shows no score and can be retried", async () => {
  let ready = false;
  await analyze({ "POST /api/assessments": () => ready ? { status: 201, body: assessment() } : apiError(503, "prediction_unavailable") });

  expect(await screen.findByText("Service de prédiction indisponible")).toBeInTheDocument();
  ready = true;
  await press("Réessayer");
  await waitFor(() => expect(router.push).toHaveBeenCalledWith("/assessments/7"));
});

function showResult(result: ReturnType<typeof assessment>) {
  navigation.params = { id: "7" };
  renderSignedIn(<ResultPage />, { "GET /api/assessments/7": { body: result }, "GET /api/assessments": { body: [result] } });
  return screen.findByText("Résultat de l’évaluation");
}

test("a low score with a high HbA1c still shows the alert", async () => {
  await showResult(assessment({ diabetesRangeTests: ["HBA1C"] }, { hba1c: 9 }));

  expect(screen.getByRole("img", { name: /Score de risque 1/ })).toBeInTheDocument();
  expect(screen.getByText("Risque faible")).toBeInTheDocument();
  const alert = screen.getByRole("alert");
  expect(alert).toHaveTextContent("HbA1c : 9 %");
  expect(alert).toHaveTextContent("doit être vérifiée par un médecin, quel que soit le score");
});

test("a normal HbA1c shows the score without the alert", async () => {
  await showResult(assessment({ probability: 0.9217, riskLabel: "HIGH" }));

  expect(screen.getByRole("img", { name: /Score de risque 92/ })).toBeInTheDocument();
  expect(screen.getByText("Risque élevé")).toBeInTheDocument();
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
});
