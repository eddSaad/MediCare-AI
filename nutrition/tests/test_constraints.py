import pytest

from app.knowledge.datasets import FoodCatalog, load_food_catalog
from app.schemas.request import NutritionProfile
from app.validators.constraints import (
    build_food_index,
    normalize_reference,
    require_candidate_food,
    select_candidates,
)


@pytest.fixture
def catalogue():
    return load_food_catalog()


@pytest.mark.parametrize("declaration", ["PEANUT", "arachide", "CACAHUETES", "F016"])
def test_peanut_allergen_is_excluded_by_code_alias_or_food_id(catalogue, declaration):
    profile = NutritionProfile(allergy_status="DECLARED", allergies=[declaration])

    result = select_candidates(profile, catalogue)

    assert result.reason_code is None
    assert result.candidates
    assert all("PEANUT" not in food.allergens for food in result.candidates)


@pytest.mark.parametrize(
    ("profile", "reason"),
    [
        (NutritionProfile(), "ALLERGY_STATUS_UNKNOWN"),
        (
            NutritionProfile(allergy_status="DECLARED", allergies=["UNKNOWN_ALLERGY"]),
            "UNSUPPORTED_ALLERGY",
        ),
        (
            NutritionProfile(allergy_status="DECLARED", allergies=["F001"]),
            "UNSUPPORTED_ALLERGY",
        ),
        (
            NutritionProfile(allergy_status="NONE", dietary_restrictions=["VEGAN", "CARNIVORE"]),
            "UNSUPPORTED_DIETARY_RESTRICTION",
        ),
        (
            NutritionProfile(allergy_status="NONE", disliked_foods=["UNKNOWN_FOOD"]),
            "UNKNOWN_DISLIKED_FOOD",
        ),
    ],
)
def test_unresolved_constraints_stop_candidate_selection(catalogue, profile, reason):
    result = select_candidates(profile, catalogue)

    assert result.candidates == ()
    assert result.reason_code == reason
    assert result.message_fr


@pytest.mark.parametrize("reference", ["F009", "oranges"])
def test_disliked_food_resolves_to_the_same_catalogue_id(catalogue, reference):
    profile = NutritionProfile(allergy_status="NONE", disliked_foods=[reference])

    result = select_candidates(profile, catalogue)

    assert result.reason_code is None
    assert "F009" not in {food.food_id for food in result.candidates}


def test_known_aliases_resolve_without_approximate_matching(catalogue):
    index = build_food_index(catalogue)

    assert index[normalize_reference("CACAHUÈTES")].food_id == "F016"
    assert index[normalize_reference("ŒUF")].food_id == "F013"
    assert normalize_reference("Sauce maison aux cacahuètes") not in index


def test_ambiguous_catalogue_alias_is_rejected(catalogue):
    data = catalogue.model_dump()
    data["foods"][0]["synonyms"].append("CACAHUÈTES")
    ambiguous = FoodCatalog.model_validate(data)

    with pytest.raises(ValueError, match="one food ID"):
        build_food_index(ambiguous)


def test_vegetarian_excludes_fish_and_meat(catalogue):
    profile = NutritionProfile(allergy_status="NONE", dietary_restrictions=["VEGETARIAN"])

    result = select_candidates(profile, catalogue)

    assert {"F012", "F015"}.isdisjoint(food.food_id for food in result.candidates)
    assert {"F013", "F014"} <= {food.food_id for food in result.candidates}


def test_combined_diet_requirements_and_allergy_are_all_enforced(catalogue):
    profile = NutritionProfile(
        allergy_status="DECLARED",
        allergies=["SESAME"],
        dietary_restrictions=["VEGAN", "VEGETARIAN", "HALAL"],
    )

    result = select_candidates(profile, catalogue)

    assert result.candidates
    assert all(
        food.vegan and food.vegetarian and food.halal_status == "candidate"
        and "SESAME" not in food.allergens
        for food in result.candidates
    )


def test_low_budget_only_ranks_candidates_and_does_not_relax_exclusions(catalogue):
    profile = NutritionProfile(
        allergy_status="DECLARED",
        allergies=["WHEAT"],
        dietary_restrictions=["HALAL"],
        budget_level="LOW",
    )

    result = select_candidates(profile, catalogue)
    bands = [food.budget_band for food in result.candidates]

    assert bands == sorted(bands)
    assert {"F004", "F014", "F015"}.isdisjoint(food.food_id for food in result.candidates)


def test_no_candidates_leads_to_clarification(catalogue):
    peanut = next(food for food in catalogue.foods if food.food_id == "F016")
    reduced = FoodCatalog(catalog_version="1.0", foods=[peanut])
    profile = NutritionProfile(allergy_status="DECLARED", allergies=["PEANUT"])

    result = select_candidates(profile, reduced)

    assert result.candidates == ()
    assert result.reason_code == "NO_CANDIDATES"


@pytest.mark.parametrize("food_id", ["UNKNOWN", "F016", "cacahuètes"])
def test_candidate_lookup_rejects_unknown_excluded_or_alias_ids(catalogue, food_id):
    profile = NutritionProfile(allergy_status="DECLARED", allergies=["PEANUT"])
    result = select_candidates(profile, catalogue)

    with pytest.raises(ValueError, match="outside the eligible candidate set"):
        require_candidate_food(result, food_id, "g")


def test_candidate_lookup_enforces_unit_and_returns_canonical_label(catalogue):
    result = select_candidates(NutritionProfile(allergy_status="NONE"), catalogue)

    assert require_candidate_food(result, "F001", "g").name_fr == "Pois chiches secs"
    with pytest.raises(ValueError, match="Unit is not allowed"):
        require_candidate_food(result, "F001", "ml")
