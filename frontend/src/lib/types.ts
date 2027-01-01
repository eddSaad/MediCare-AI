// Types mirroring the backend DTOs (backend/src/main/java/com/medicare/backend/dto)

export type Role = "USER" | "ADMIN";
export type Gender = "MALE" | "FEMALE";
export type EducationLevel =
  | "LESS_THAN_PRIMARY"
  | "PRIMARY_SCHOOL"
  | "MIDDLE_SCHOOL"
  | "HIGH_SCHOOL_INCOMPLETE"
  | "BACCALAUREAT"
  | "UNIVERSITY_INCOMPLETE_OR_SHORT_CYCLE"
  | "UNIVERSITY_DEGREE";
export type CurrentSmoking = "EVERY_DAY" | "SOME_DAYS" | "NOT_AT_ALL";
export type ActivityUnit = "DAY" | "WEEK" | "MONTH" | "YEAR";
export type RiskLabel = "LOW" | "MEDIUM" | "HIGH";
export type LabTestType = "HBA1C" | "FASTING_GLUCOSE";

export interface User {
  id: number;
  email: string;
  role: Role;
  enabled: boolean;
  createdAt: string;
}

export interface AuthResponse {
  token: string;
  user: User;
}

export interface Profile {
  firstName: string | null;
  lastName: string | null;
  birthDate: string | null;
  age: number | null;
  gender: Gender | null;
  educationLevel: EducationLevel | null;
  phone: string | null;
  city: string | null;
  completionPercent: number;
  missingFields: string[];
}

export type ProfileRequest = Omit<Profile, "age" | "completionPercent" | "missingFields">;

/** The 18 inputs of the prediction contract, as sent to POST /api/assessments. */
export interface AssessmentRequest {
  age: number;
  gender: Gender;
  educationLevel: EducationLevel;
  heightCm: number;
  weightKg: number;
  waistCm: number;
  hipCm: number;
  toldHighBloodPressure: boolean;
  toldHighCholesterol: boolean;
  takingCholesterolMedication: boolean;
  sleepHours: number;
  everSmoked: boolean;
  currentSmoking: CurrentSmoking | null;
  vigorousActivityFrequency: number;
  vigorousActivityUnit: ActivityUnit | null;
  vigorousActivityMinutes: number | null;
  hba1c: number;
  fastingGlucose: number;
}

/** Prefill values: anything can still be unknown. */
export type AssessmentValues = { [K in keyof AssessmentRequest]: AssessmentRequest[K] | null };

export interface AssessmentPrefill {
  values: AssessmentValues;
  lastRecordAt: string | null;
  hba1cTakenOn: string | null;
  fastingGlucoseTakenOn: string | null;
}

export interface HealthRecord extends AssessmentRequest {
  id: number;
  recordedAt: string;
  bmi: number | null;
  waistToHipRatio: number | null;
}

export interface Assessment {
  id: number;
  createdAt: string;
  riskLabel: RiskLabel;
  probability: number;
  modelName: string;
  modelVersion: string;
  predictionId: string;
  preview: boolean;
  /** Lab values in the diabetes range, whatever the score is. */
  diabetesRangeTests: LabTestType[];
  healthRecord: HealthRecord;
}

export interface LabTest {
  id: number;
  type: LabTestType;
  unit: string;
  value: number;
  takenOn: string;
  note: string | null;
}

export interface LabTestRequest {
  type: LabTestType;
  value: number;
  takenOn: string;
  note: string | null;
}

export interface AdminUser {
  id: number;
  email: string;
  firstName: string | null;
  lastName: string | null;
  city: string | null;
  role: Role;
  enabled: boolean;
  createdAt: string;
  profileCompletion: number;
  assessmentCount: number;
  lastAssessmentAt: string | null;
}

export interface AdminStats {
  totalUsers: number;
  activeUsers: number;
  disabledUsers: number;
  admins: number;
  totalAssessments: number;
  previewAssessments: number;
  lowRisk: number;
  mediumRisk: number;
  highRisk: number;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ErrorDetail {
  field: string;
  rule: string;
  message: string;
}

export type NutritionObjective =
  | "BALANCED" | "PREVENTION" | "WEIGHT_MAINTENANCE" | "WEIGHT_LOSS"
  | "GLYCEMIC_SUPPORT" | "CARDIOVASCULAR_SUPPORT";

export type NutritionAllergyStatus = "NONE" | "DECLARED" | "UNKNOWN";
export type NutritionBudgetLevel = "LOW" | "MEDIUM" | "HIGH" | "UNSPECIFIED";
export type NutritionScreeningAnswer = "yes" | "no" | "unknown";

export interface NutritionScreening {
  diagnosedDiabetes: NutritionScreeningAnswer;
  pregnancy: NutritionScreeningAnswer;
  kidneyDisease: NutritionScreeningAnswer;
  eatingDisorder: NutritionScreeningAnswer;
  hypoglycemiaRiskMedication: NutritionScreeningAnswer;
  concerningSymptoms: NutritionScreeningAnswer;
  otherMedicalCondition: NutritionScreeningAnswer;
}

export interface NutritionProfileData {
  objectives: NutritionObjective[];
  allergyStatus: NutritionAllergyStatus;
  allergies: string[];
  dietaryRestrictions: string[];
  dislikedFoods: string[];
  budgetLevel: NutritionBudgetLevel;
  budgetMad: number | null;
  cuisine: string | null;
  cookingTimeMinutes: number | null;
  mealsPerDay: 3 | 4;
  screening: NutritionScreening;
  language: "fr";
}

export type NutritionProfile =
  | { configured: false; version: 0; updatedAt: null; profile: null }
  | { configured: true; version: number; updatedAt: string; profile: NutritionProfileData };

export type NutritionPlanType = "advice" | "daily" | "weekly";
export type NutritionPlanStatus = "VALID" | "GENERAL_ONLY" | "REFERRED";

export interface NutritionPlanSummary {
  id: number;
  assessmentId: number | null;
  planType: NutritionPlanType;
  status: "VALID";
  profileVersion: number;
  stale: boolean;
  syntheticDemo: boolean;
  createdAt: string;
}

export interface NutritionPlanPage {
  items: NutritionPlanSummary[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface NutritionPlanResult {
  plan: NutritionPlanSummary | null;
  recommendation: {
    syntheticDemo: boolean;
    /** false for older plans made from a fictional patient. */
    profileUsed: boolean;
    saved: boolean;
    requestId: string;
    planType: NutritionPlanType;
    status: NutritionPlanStatus;
    provider: string;
    recommendations: string[] | null;
    warnings: string[] | null;
    sourceIds: string[] | null;
    reasonCodes: string[] | null;
    message: string | null;
    days: {
      day: number;
      meals: {
        slot: string;
        title: string;
        ingredients: { foodId: string; label: string; quantity: number; unit: string }[];
        preparation: string | null;
      }[];
    }[];
  };
  provenance: {
    schemaVersion: string;
    model: string | null;
    engineVersion: string | null;
    rulesVersion: string | null;
    promptVersion: string | null;
    knowledgeVersion: string | null;
    catalogVersion: string | null;
    generatedAt: string;
  };
}

/** Answer from the diabetes guide. No source when the guide does not cover the question. */
export interface ChatAnswer {
  answer: string;
  sources: { document: string; page: number }[];
}
