import re
import unicodedata
from dataclasses import dataclass
from typing import Literal, get_args

from app.knowledge.datasets import Allergen, Food, FoodCatalog
from app.schemas.request import NutritionProfile
from app.schemas.response import IngredientUnit

ConstraintReason = Literal[
    "ALLERGY_STATUS_UNKNOWN",
    "UNSUPPORTED_ALLERGY",
    "UNSUPPORTED_DIETARY_RESTRICTION",
    "UNKNOWN_DISLIKED_FOOD",
    "NO_CANDIDATES",
]

SUPPORTED_ALLERGENS = frozenset(get_args(Allergen))
SUPPORTED_RESTRICTIONS = frozenset({"VEGAN", "VEGETARIAN", "HALAL"})
ALLERGEN_ALIASES = {
    "arachide": "PEANUT",
    "arachides": "PEANUT",
    "cacahuete": "PEANUT",
    "cacahuetes": "PEANUT",
    "ble": "WHEAT",
    "crustaces": "CRUSTACEAN_SHELLFISH",
    "fruits a coque": "TREE_NUT",
    "lait": "MILK",
    "oeuf": "EGG",
    "oeufs": "EGG",
    "poisson": "FISH",
    "sesame": "SESAME",
    "soja": "SOY",
}

CLARIFICATION_MESSAGES = {
    "ALLERGY_STATUS_UNKNOWN": "Confirmez vos allergies avant de demander un programme.",
    "UNSUPPORTED_ALLERGY": "Précisez les allergies à prendre en compte. Le catalogue ne couvre pas cette déclaration.",
    "UNSUPPORTED_DIETARY_RESTRICTION": "Précisez les restrictions alimentaires à appliquer.",
    "UNKNOWN_DISLIKED_FOOD": "Précisez l’aliment à exclure du catalogue.",
    "NO_CANDIDATES": "Le catalogue ne contient aucun aliment répondant à toutes les contraintes.",
}


@dataclass(frozen=True)
class CandidateSelection:
    candidates: tuple[Food, ...] = ()
    reason_code: ConstraintReason | None = None

    @property
    def message_fr(self) -> str | None:
        return CLARIFICATION_MESSAGES[self.reason_code] if self.reason_code else None


def normalize_reference(value: str) -> str:
    text = unicodedata.normalize("NFKD", value.casefold().replace("œ", "oe"))
    without_accents = "".join(char for char in text if not unicodedata.combining(char))
    return re.sub(r"[^a-z0-9]+", " ", without_accents).strip()


def build_food_index(catalogue: FoodCatalog) -> dict[str, Food]:
    index = {}
    for food in catalogue.foods:
        for reference in (food.food_id, food.name_fr, *food.synonyms):
            key = normalize_reference(reference)
            previous = index.setdefault(key, food)
            if previous.food_id != food.food_id:
                raise ValueError("Catalogue references must resolve to one food ID")
    return index


def resolve_allergens(declarations: list[str], food_index: dict[str, Food]) -> set[str] | None:
    allergens = set()
    for declaration in declarations:
        canonical_code = declaration.upper()
        if canonical_code in SUPPORTED_ALLERGENS:
            allergens.add(canonical_code)
            continue

        key = normalize_reference(declaration)
        alias = ALLERGEN_ALIASES.get(key)
        if alias is not None:
            allergens.add(alias)
            continue

        food = food_index.get(key)
        if food is None or not food.allergens:
            return None
        allergens.update(food.allergens)
    return allergens


def meets_dietary_restrictions(food: Food, restrictions: set[str]) -> bool:
    return (
        ("VEGAN" not in restrictions or food.vegan)
        and ("VEGETARIAN" not in restrictions or food.vegetarian)
        and ("HALAL" not in restrictions or food.halal_status == "candidate")
    )


def select_candidates(profile: NutritionProfile, catalogue: FoodCatalog) -> CandidateSelection:
    if profile.allergy_status == "UNKNOWN":
        return CandidateSelection(reason_code="ALLERGY_STATUS_UNKNOWN")

    food_index = build_food_index(catalogue)
    allergens = resolve_allergens(profile.allergies, food_index)
    if allergens is None:
        return CandidateSelection(reason_code="UNSUPPORTED_ALLERGY")

    restrictions = {restriction.upper() for restriction in profile.dietary_restrictions}
    if not restrictions <= SUPPORTED_RESTRICTIONS:
        return CandidateSelection(reason_code="UNSUPPORTED_DIETARY_RESTRICTION")

    disliked_food_ids = set()
    for reference in profile.disliked_foods:
        food = food_index.get(normalize_reference(reference))
        if food is None:
            return CandidateSelection(reason_code="UNKNOWN_DISLIKED_FOOD")
        disliked_food_ids.add(food.food_id)

    candidates = [
        food for food in catalogue.foods
        if food.food_id not in disliked_food_ids
        and allergens.isdisjoint(food.allergens)
        and meets_dietary_restrictions(food, restrictions)
    ]
    if not candidates:
        return CandidateSelection(reason_code="NO_CANDIDATES")

    if profile.budget_level == "LOW":
        candidates.sort(key=lambda food: food.budget_band != "lower_cost_candidate")
    return CandidateSelection(candidates=tuple(candidates))


def find_allergens(profile: NutritionProfile, food_ids: set[str], catalogue: FoodCatalog) -> set[str]:
    """Declared allergens present in a finished plan, checked without the candidate list."""
    declared = resolve_allergens(profile.allergies, build_food_index(catalogue))
    if declared is None:
        raise ValueError("Declared allergies cannot be checked")
    foods = {food.food_id: food for food in catalogue.foods}
    return {
        allergen for food_id in food_ids for allergen in foods[food_id].allergens
        if allergen in declared
    }


def require_candidate_food(
    selection: CandidateSelection, food_id: str, unit: IngredientUnit
) -> Food:
    food = next((candidate for candidate in selection.candidates if candidate.food_id == food_id), None)
    if food is None:
        raise ValueError("Food ID is outside the eligible candidate set")
    if unit not in food.units:
        raise ValueError("Unit is not allowed for this food ID")
    return food
