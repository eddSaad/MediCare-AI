import { render } from "@testing-library/react";
import { vi } from "vitest";
import { AuthProvider } from "@/context/AuthContext";
import type { Assessment, HealthRecord, NutritionPlanResult } from "@/lib/types";

/** What the mocked next/navigation returns; the router keeps the same identity between renders. */
export const navigation = { pathname: "/dashboard", params: {} as Record<string, string>, search: "" };
export const router = { push: vi.fn(), replace: vi.fn() };

type Reply = { status?: number; body?: unknown };
export type Routes = Record<string, Reply | ((body: unknown) => Reply)>;

export const apiError = (status: number, code: string, details: unknown[] = []): Reply => ({
  status, body: { error: { code, message: "technical message", details } },
});

/** Fake backend: answers "METHOD /path", and fails on any call the test did not expect. */
export function fakeBackend(routes: Routes) {
  const calls: { route: string; body: unknown; token: string | null }[] = [];
  vi.stubGlobal("fetch", vi.fn(async (input: string, init: RequestInit = {}) => {
    const url = new URL(input);
    const route = `${init.method ?? "GET"} ${url.pathname}`;
    const body = init.body ? JSON.parse(String(init.body)) : undefined;
    calls.push({ route, body, token: new Headers(init.headers).get("Authorization") });
    const reply = routes[route];
    if (!reply) throw new Error(`Unexpected call: ${route}`);
    const { status = 200, body: answer } = typeof reply === "function" ? reply(body) : reply;
    return new Response(answer === undefined ? null : JSON.stringify(answer), { status });
  }));
  return calls;
}

export const SESSION: Routes = {
  "GET /api/account": { body: { id: 1, email: "test@example.test", role: "USER", enabled: true, createdAt: "2026-12-01T10:00:00Z" } },
  "GET /api/profile": { body: { firstName: "Test", lastName: null, completionPercent: 50, missingFields: [] } },
};

/** Renders with the real AuthProvider, as a signed-in user. */
export function renderSignedIn(page: React.ReactNode, routes: Routes = {}) {
  localStorage.setItem("medicare.token", "test-token");
  const calls = fakeBackend({ ...SESSION, ...routes });
  render(<AuthProvider>{page}</AuthProvider>);
  return calls;
}

const record: HealthRecord = {
  id: 5, recordedAt: "2026-12-20T10:00:00Z", bmi: 21.3, waistToHipRatio: 0.73,
  age: 25, gender: "FEMALE", educationLevel: "UNIVERSITY_DEGREE", heightCm: 168, weightKg: 60, waistCm: 70, hipCm: 96,
  toldHighBloodPressure: false, toldHighCholesterol: false, takingCholesterolMedication: false,
  sleepHours: 7, everSmoked: false, currentSmoking: null,
  vigorousActivityFrequency: 0, vigorousActivityUnit: null, vigorousActivityMinutes: null,
  hba1c: 5.1, fastingGlucose: 85,
};

export const assessment = (changes: Partial<Assessment> = {}, lab: Partial<HealthRecord> = {}): Assessment => ({
  id: 7, createdAt: "2026-12-20T10:00:00Z", riskLabel: "LOW", probability: 0.0131,
  modelName: "diabetes_risk_model", modelVersion: "1.0.0", predictionId: "p-1", preview: false,
  diabetesRangeTests: [], healthRecord: { ...record, ...lab }, ...changes,
});

export const planResult = (changes: Partial<NutritionPlanResult["recommendation"]> = {}): NutritionPlanResult => ({
  plan: null,
  recommendation: {
    status: "VALID", syntheticDemo: true, profileUsed: true, saved: false, requestId: "r-1", planType: "weekly",
    provider: "mock", recommendations: [], warnings: [], sourceIds: [], reasonCodes: [], message: null, days: [], ...changes,
  },
  provenance: {
    schemaVersion: "1.0", model: null, engineVersion: null, rulesVersion: null, promptVersion: null,
    knowledgeVersion: null, catalogVersion: null, generatedAt: "2026-12-20T10:00:00Z",
  },
});
