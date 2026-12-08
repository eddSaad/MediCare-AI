// Assessment form rules: the 18 fields of the prediction contract, grouped in steps.
// Ranges are the same as the backend (AssessmentRequest.java).

import { EDUCATION_LABELS, GENDER_LABELS, SMOKING_LABELS, UNIT_LABELS, options } from "./labels";
import type { AssessmentRequest, AssessmentValues } from "./types";

export type FieldKey = keyof AssessmentRequest;

interface NumberField {
  kind: "number";
  key: FieldKey;
  label: string;
  unit: string;
  min: number;
  max: number;
  integer?: boolean;
  minExclusive?: boolean; // sleep must be > 0
  hint?: string;
}

interface ChoiceField {
  kind: "choice";
  key: FieldKey;
  label: string;
  short?: string; // label used on the review step
  options: { value: string | boolean; label: string }[];
  stack?: boolean;
}

export type FieldDef = NumberField | ChoiceField;

const YES_NO = [
  { value: true, label: "Oui" },
  { value: false, label: "Non" },
];

const F: Record<FieldKey, FieldDef> = {
  age: { kind: "number", key: "age", label: "Âge", unit: "ans", min: 18, max: 80, integer: true },
  gender: { kind: "choice", key: "gender", label: "Sexe", options: options(GENDER_LABELS) },
  educationLevel: { kind: "choice", key: "educationLevel", label: "Niveau d’études", options: options(EDUCATION_LABELS), stack: true },
  heightCm: { kind: "number", key: "heightCm", label: "Taille", unit: "cm", min: 100, max: 250 },
  weightKg: { kind: "number", key: "weightKg", label: "Poids", unit: "kg", min: 30, max: 300 },
  waistCm: { kind: "number", key: "waistCm", label: "Tour de taille", unit: "cm", min: 40, max: 200 },
  hipCm: { kind: "number", key: "hipCm", label: "Tour de hanches", unit: "cm", min: 50, max: 200 },
  toldHighBloodPressure: { kind: "choice", key: "toldHighBloodPressure", label: "Un médecin vous a-t-il dit que vous aviez une tension artérielle élevée ?", short: "Tension élevée", options: YES_NO },
  toldHighCholesterol: { kind: "choice", key: "toldHighCholesterol", label: "Un médecin vous a-t-il dit que vous aviez un cholestérol élevé ?", short: "Cholestérol élevé", options: YES_NO },
  takingCholesterolMedication: { kind: "choice", key: "takingCholesterolMedication", label: "Prenez-vous un traitement contre le cholestérol ?", short: "Traitement cholestérol", options: YES_NO },
  sleepHours: { kind: "number", key: "sleepHours", label: "Heures de sommeil par nuit", unit: "h", min: 0, max: 24, minExclusive: true, hint: "En moyenne, sur une nuit habituelle." },
  everSmoked: { kind: "choice", key: "everSmoked", label: "Avez-vous fumé au moins 100 cigarettes dans votre vie ?", short: "100 cigarettes ou plus", options: YES_NO },
  currentSmoking: { kind: "choice", key: "currentSmoking", label: "Fumez-vous actuellement ?", short: "Fume actuellement", options: options(SMOKING_LABELS) },
  vigorousActivityFrequency: { kind: "number", key: "vigorousActivityFrequency", label: "Activité physique intense : combien de fois ?", unit: "fois", min: 0, max: 100, integer: true, hint: "Course, football, natation… 0 si aucune." },
  vigorousActivityUnit: { kind: "choice", key: "vigorousActivityUnit", label: "Fréquence", options: options(UNIT_LABELS) },
  vigorousActivityMinutes: { kind: "number", key: "vigorousActivityMinutes", label: "Durée par séance", unit: "min", min: 1, max: 600 },
  hba1c: { kind: "number", key: "hba1c", label: "HbA1c", unit: "%", min: 3, max: 20 },
  fastingGlucose: { kind: "number", key: "fastingGlucose", label: "Glycémie à jeun", unit: "mg/dL", min: 40, max: 600 },
};

export interface Step {
  name: string;
  title: string;
  intro: string;
  fields: (v: AssessmentValues) => FieldDef[];
}

export const STEPS: Step[] = [
  { name: "Personnel", title: "Informations personnelles", intro: "Reprises de votre profil. Modifiez-les si besoin.", fields: () => [F.age, F.gender, F.educationLevel] },
  { name: "Corps", title: "Mesures du corps", intro: "Mesurez votre tour de taille au niveau du nombril.", fields: () => [F.heightCm, F.weightKg, F.waistCm, F.hipCm] },
  { name: "Antécédents", title: "Antécédents médicaux", intro: "Répondez selon ce qu’un médecin vous a déjà dit.", fields: () => [F.toldHighBloodPressure, F.toldHighCholesterol, F.takingCholesterolMedication] },
  {
    name: "Mode de vie",
    title: "Mode de vie",
    intro: "Sommeil, tabac et activité physique intense.",
    // Skip patterns of the contract: smoking status only for smokers, activity details only if frequency > 0
    fields: (v) => [
      F.sleepHours,
      F.everSmoked,
      ...(v.everSmoked ? [F.currentSmoking] : []),
      F.vigorousActivityFrequency,
      ...((v.vigorousActivityFrequency ?? 0) > 0 ? [F.vigorousActivityUnit, F.vigorousActivityMinutes] : []),
    ],
  },
  { name: "Clinique", title: "Analyses cliniques", intro: "Valeurs de votre dernier bilan sanguin.", fields: () => [F.hba1c, F.fastingGlucose] },
  { name: "Revue", title: "Vérifiez vos réponses", intro: "Relisez avant de lancer l’analyse.", fields: () => [] },
];

export const REVIEW_STEP = STEPS.length - 1;

/** Error message for one field, or undefined when valid. */
export function fieldError(field: FieldDef, v: AssessmentValues): string | undefined {
  const value = v[field.key];
  if (value === null || value === undefined) return "Ce champ est obligatoire.";
  if (field.kind === "choice") return undefined;

  const x = value as number;
  if (field.key === "age" && (x < 18 || x > 80)) return "L’évaluation est disponible de 18 à 80 ans.";
  if (field.integer && !Number.isInteger(x)) return "Saisissez un nombre entier.";
  const tooLow = field.minExclusive ? x <= field.min : x < field.min;
  if (tooLow || x > field.max) {
    return field.minExclusive
      ? `Plus de ${field.min} et au plus ${field.max} ${field.unit}.`
      : `Entre ${field.min} et ${field.max} ${field.unit}.`;
  }
  return undefined;
}

export function stepErrors(step: number, v: AssessmentValues): Partial<Record<FieldKey, string>> {
  const errors: Partial<Record<FieldKey, string>> = {};
  for (const field of STEPS[step].fields(v)) {
    const error = fieldError(field, v);
    if (error) errors[field.key] = error;
  }
  return errors;
}

/** Builds the request; fields that do not apply are sent as null (the backend drops them). */
export function toRequest(v: AssessmentValues): AssessmentRequest {
  const active = (v.vigorousActivityFrequency ?? 0) > 0;
  return {
    ...(v as AssessmentRequest),
    currentSmoking: v.everSmoked ? v.currentSmoking : null,
    vigorousActivityUnit: active ? v.vigorousActivityUnit : null,
    vigorousActivityMinutes: active ? v.vigorousActivityMinutes : null,
  };
}

/** Readable value for the review step and comparisons. */
export function displayValue(field: FieldDef, value: unknown): string {
  if (value === null || value === undefined) return "—";
  if (field.kind === "choice") return field.options.find((o) => o.value === value)?.label ?? String(value);
  return `${(value as number).toLocaleString("fr-FR")} ${field.unit}`;
}

export const FIELDS = F;
