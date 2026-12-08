import type {
  NutritionAllergyStatus, NutritionBudgetLevel, NutritionObjective, NutritionProfileData,
  NutritionScreening, NutritionScreeningAnswer,
} from "@/lib/types";

export const OBJECTIVE_LABELS = {
  BALANCED: "Alimentation équilibrée",
  PREVENTION: "Prévention",
  WEIGHT_MAINTENANCE: "Maintien du poids",
  WEIGHT_LOSS: "Perte de poids",
  GLYCEMIC_SUPPORT: "Équilibre glycémique",
  CARDIOVASCULAR_SUPPORT: "Santé cardiovasculaire",
} satisfies Record<NutritionObjective, string>;

export const ALLERGY_STATUS_LABELS = {
  UNKNOWN: "Je ne sais pas",
  NONE: "Aucune allergie connue",
  DECLARED: "Allergies déclarées",
} satisfies Record<NutritionAllergyStatus, string>;

export const ALLERGEN_LABELS = {
  MILK: "Lait", EGG: "Œuf", FISH: "Poisson", CRUSTACEAN_SHELLFISH: "Crustacés",
  TREE_NUT: "Fruits à coque", PEANUT: "Arachides", WHEAT: "Blé", SOY: "Soja", SESAME: "Sésame",
};

export const RESTRICTION_LABELS = {
  HALAL: "Halal", VEGETARIAN: "Végétarien", VEGAN: "Végétalien",
};

export const BUDGET_LABELS = {
  UNSPECIFIED: "Non précisé", LOW: "Économique", MEDIUM: "Intermédiaire", HIGH: "Flexible",
} satisfies Record<NutritionBudgetLevel, string>;

export const SCREENING_LABELS = {
  unknown: "Je ne sais pas", no: "Non", yes: "Oui",
} satisfies Record<NutritionScreeningAnswer, string>;

export const SCREENING_QUESTIONS = {
  diagnosedDiabetes: "Un diabète vous a-t-il été diagnostiqué ?",
  pregnancy: "Êtes-vous enceinte ?",
  kidneyDisease: "Avez-vous une maladie rénale ?",
  eatingDisorder: "Avez-vous un trouble du comportement alimentaire ?",
  hypoglycemiaRiskMedication: "Prenez-vous un traitement qui peut provoquer une hypoglycémie ?",
  concerningSymptoms: "Avez-vous actuellement des symptômes préoccupants ?",
  otherMedicalCondition: "Avez-vous une autre affection qui influence votre alimentation ?",
} satisfies Record<keyof NutritionScreening, string>;

export const EMPTY_NUTRITION_PROFILE: NutritionProfileData = {
  objectives: [], allergyStatus: "UNKNOWN", allergies: [], dietaryRestrictions: [], dislikedFoods: [],
  budgetLevel: "UNSPECIFIED", budgetMad: null, cuisine: null, cookingTimeMinutes: null, mealsPerDay: 3,
  language: "fr",
  screening: {
    diagnosedDiabetes: "unknown", pregnancy: "unknown", kidneyDisease: "unknown", eatingDisorder: "unknown",
    hypoglycemiaRiskMedication: "unknown", concerningSymptoms: "unknown", otherMedicalCondition: "unknown",
  },
};

// Display labels for the Nutrition service catalogue v1.0.
export const FOOD_LABELS = {
  F001: "Pois chiches secs",
  F002: "Lentilles sèches",
  F003: "Haricots blancs secs",
  F004: "Semoule de blé dur nature",
  F005: "Riz complet nature",
  F006: "Tomate fraîche",
  F007: "Carotte fraîche",
  F008: "Courgette fraîche",
  F009: "Orange fraîche",
  F010: "Pomme fraîche",
  F011: "Huile d’olive nature",
  F012: "Sardines fraîches nature",
  F013: "Œuf de poule",
  F014: "Yaourt nature au lait de vache",
  F015: "Blanc de poulet nature",
  F016: "Arachides nature",
  F017: "Graines de sésame nature",
  F018: "Amandes nature",
  F019: "Pommes de terre fraîches",
  F020: "Oignon frais",
};
