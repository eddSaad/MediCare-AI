// French labels for the API enums (the UI never shows raw codes)
import type { ActivityUnit, CurrentSmoking, EducationLevel, Gender, LabTestType, RiskLabel, Role } from "./types";

export const GENDER_LABELS: Record<Gender, string> = {
  MALE: "Homme",
  FEMALE: "Femme",
};

export const EDUCATION_LABELS: Record<EducationLevel, string> = {
  LESS_THAN_PRIMARY: "Moins que le primaire",
  PRIMARY_SCHOOL: "École primaire",
  MIDDLE_SCHOOL: "Collège",
  HIGH_SCHOOL_INCOMPLETE: "Lycée, sans bac",
  BACCALAUREAT: "Baccalauréat",
  UNIVERSITY_INCOMPLETE_OR_SHORT_CYCLE: "Université incomplète ou cycle court (DEUG, DUT, BTS)",
  UNIVERSITY_DEGREE: "Diplôme universitaire (licence ou plus)",
};

export const SMOKING_LABELS: Record<CurrentSmoking, string> = {
  EVERY_DAY: "Tous les jours",
  SOME_DAYS: "Certains jours",
  NOT_AT_ALL: "Plus du tout",
};

export const UNIT_LABELS: Record<ActivityUnit, string> = {
  DAY: "Par jour",
  WEEK: "Par semaine",
  MONTH: "Par mois",
  YEAR: "Par an",
};

export const RISK_LABELS: Record<RiskLabel, string> = {
  LOW: "Risque faible",
  MEDIUM: "Risque modéré",
  HIGH: "Risque élevé",
};

export const LAB_TEST_LABELS: Record<LabTestType, string> = {
  HBA1C: "HbA1c",
  FASTING_GLUCOSE: "Glycémie à jeun",
};

// Same ranges as the backend (LabTestType enum)
export const LAB_TEST_RANGES: Record<LabTestType, { unit: string; min: number; max: number }> = {
  HBA1C: { unit: "%", min: 3, max: 20 },
  FASTING_GLUCOSE: { unit: "mg/dL", min: 40, max: 600 },
};

export const ROLE_LABELS: Record<Role, string> = {
  USER: "Utilisateur",
  ADMIN: "Admin",
};

export const PROFILE_FIELD_LABELS: Record<string, string> = {
  firstName: "prénom",
  lastName: "nom",
  birthDate: "date de naissance",
  gender: "sexe",
  educationLevel: "niveau d’études",
  phone: "téléphone",
  city: "ville",
};

/** Turns a label map into options for ChoiceGroup / select. */
export function options<T extends string>(labels: Record<T, string>) {
  return (Object.keys(labels) as T[]).map((value) => ({ value, label: labels[value] }));
}
