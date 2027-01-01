import type {
  AdminStats, AdminUser, Assessment, AssessmentPrefill, AssessmentRequest, AuthResponse, ChatAnswer, ErrorDetail,
  HealthRecord, LabTest, LabTestRequest, NutritionPlanPage, NutritionPlanResult, NutritionPlanType,
  NutritionProfile, NutritionProfileData, Page, Profile, ProfileRequest, Role, User,
} from "./types";

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";
const TOKEN_KEY = "medicare.token";

/** Error returned by the backend: {"error": {"code", "message", "details"}}. */
export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public details: ErrorDetail[] = [],
  ) {
    super(message);
  }
}

export const tokenStore = {
  get: () => (typeof window === "undefined" ? null : localStorage.getItem(TOKEN_KEY)),
  set: (token: string) => localStorage.setItem(TOKEN_KEY, token),
  clear: () => localStorage.removeItem(TOKEN_KEY),
};

// Called when the backend answers 401: the session is over
let onUnauthorized: () => void = () => {};
export function setUnauthorizedHandler(handler: () => void) {
  onUnauthorized = handler;
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = tokenStore.get();
  let response: Response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      ...init,
      headers: {
        ...(init.body ? { "Content-Type": "application/json" } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...init.headers,
      },
    });
  } catch {
    throw new ApiError(0, "network_error", "Impossible de joindre le serveur.");
  }

  if (response.status === 401 && token) {
    onUnauthorized();
  }
  if (!response.ok) {
    const body = await response.json().catch(() => null);
    const error = body?.error;
    throw new ApiError(response.status, error?.code ?? "http_error", error?.message ?? response.statusText, error?.details ?? []);
  }
  return response.status === 204 || response.status === 202 ? (undefined as T) : response.json();
}

const get = <T>(path: string) => request<T>(path);
const send = <T>(method: string, path: string, body?: unknown) =>
  request<T>(path, { method, body: body === undefined ? undefined : JSON.stringify(body) });

// ---------- endpoints, grouped like the backend controllers ----------

export const authApi = {
  login: (email: string, password: string) => send<AuthResponse>("POST", "/api/auth/login", { email, password }),
  register: (email: string, password: string) => send<AuthResponse>("POST", "/api/auth/register", { email, password }),
  forgotPassword: (email: string) => send<void>("POST", "/api/auth/forgot-password", { email }),
};

export const accountApi = {
  me: () => get<User>("/api/account"),
  changePassword: (currentPassword: string, newPassword: string) =>
    send<AuthResponse>("PUT", "/api/account/password", { currentPassword, newPassword }),
  delete: () => send<void>("DELETE", "/api/account"),
};

export const profileApi = {
  get: () => get<Profile>("/api/profile"),
  update: (profile: ProfileRequest) => send<Profile>("PUT", "/api/profile", profile),
};

export const nutritionApi = {
  getProfile: () => get<NutritionProfile>("/api/nutrition/profile"),
  updateProfile: (version: number, profile: NutritionProfileData) =>
    send<NutritionProfile>("PUT", "/api/nutrition/profile", { version, profile }),
  generate: (assessmentId: number, planType: NutritionPlanType, profileVersion: number) =>
    send<NutritionPlanResult>("POST", "/api/nutrition/plans", { assessmentId, planType, profileVersion }),
  listPlans: (page: number, size = 10) =>
    get<NutritionPlanPage>(`/api/nutrition/plans?page=${page}&size=${size}`),
  getPlan: (id: number) => get<NutritionPlanResult>(`/api/nutrition/plans/${id}`),
  deletePlan: (id: number) => send<void>("DELETE", `/api/nutrition/plans/${id}`),
};

export const chatApi = {
  ask: (question: string) => send<ChatAnswer>("POST", "/api/chat", { question }),
};

export const assessmentApi = {
  prefill: () => get<AssessmentPrefill>("/api/assessments/prefill"),
  create: (input: AssessmentRequest) => send<Assessment>("POST", "/api/assessments", input),
  list: () => get<Assessment[]>("/api/assessments"),
  get: (id: number | string) => get<Assessment>(`/api/assessments/${id}`),
};

export const healthRecordApi = {
  list: () => get<HealthRecord[]>("/api/health-records"),
};

export const labTestApi = {
  list: () => get<LabTest[]>("/api/lab-tests"),
  create: (input: LabTestRequest) => send<LabTest>("POST", "/api/lab-tests", input),
  update: (id: number, input: LabTestRequest) => send<LabTest>("PUT", `/api/lab-tests/${id}`, input),
  delete: (id: number) => send<void>("DELETE", `/api/lab-tests/${id}`),
};

export const adminApi = {
  users: (params: { search?: string; role?: Role; enabled?: boolean; page?: number }) => {
    const query = new URLSearchParams();
    Object.entries(params).forEach(([key, value]) => value !== undefined && value !== "" && query.set(key, String(value)));
    return get<Page<AdminUser>>(`/api/admin/users?${query}`);
  },
  user: (id: number) => get<AdminUser>(`/api/admin/users/${id}`),
  setStatus: (id: number, enabled: boolean) => send<AdminUser>("PATCH", `/api/admin/users/${id}/status`, { enabled }),
  setRole: (id: number, role: Role) => send<AdminUser>("PATCH", `/api/admin/users/${id}/role`, { role }),
  stats: () => get<AdminStats>("/api/admin/stats"),
};
