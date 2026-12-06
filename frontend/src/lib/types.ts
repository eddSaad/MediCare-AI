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
