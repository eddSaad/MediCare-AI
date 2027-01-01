import { ApiError } from "@/lib/api";
import type { NutritionPlanType } from "@/lib/types";

export const PLAN_LABELS = {
  advice: "Conseils généraux",
  daily: "Programme 1 jour",
  weekly: "Programme 7 jours",
} satisfies Record<NutritionPlanType, string>;

export const MEAL_LABELS: Record<string, string> = {
  breakfast: "Petit-déjeuner", lunch: "Déjeuner", dinner: "Dîner", snack: "Collation",
};

export function generationError(error: unknown) {
  if (error instanceof ApiError) {
    if (error.code === "nutrition_profile_version_conflict") {
      return "Votre profil a changé. Actualisez la page pour utiliser sa dernière version.";
    }
    if (error.code === "nutrition_profile_required") return "Enregistrez votre profil avant de générer un résultat.";
    if (error.code === "nutrition_allergy_status_unknown") {
      return "Précisez vos allergies dans votre profil nutritionnel : sans cette réponse, aucun programme n’est proposé.";
    }
    if (error.code === "nutrition_screening_incomplete") {
      return "Répondez par oui ou non à toutes les questions de sécurité de votre profil nutritionnel.";
    }
    if (error.code === "nutrition_no_candidates") {
      return "Aucun aliment du catalogue ne respecte toutes vos contraintes.";
    }
    if (error.code.startsWith("nutrition_un")) {
      return "Une allergie, une restriction ou un aliment de votre profil n’est pas reconnu. Aucun programme n’est proposé.";
    }
    if (error.status === 404) return "Ce bilan n’est plus disponible. Actualisez la page pour en choisir un autre.";
    if (error.status === 422) return "La demande est invalide. Vérifiez le bilan et le type de programme.";
    if (error.status === 429) return "Trop de demandes. Attendez un instant avant de réessayer.";
    if (error.status === 503) return "Le service Nutrition est indisponible. Réessayez plus tard.";
    if (error.status === 504) return "Le service Nutrition a mis trop de temps à répondre.";
    if (error.status === 0) return "Impossible de joindre le serveur. Vérifiez votre connexion.";
  }
  return "Impossible de générer le résultat nutritionnel.";
}
