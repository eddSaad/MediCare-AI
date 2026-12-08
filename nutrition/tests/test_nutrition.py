import json
from datetime import datetime, timezone
from pathlib import Path

import pytest
from httpx import ASGITransport, AsyncClient
from pydantic import TypeAdapter, ValidationError

from app.config import Settings
from app.knowledge.composition import FoodComposition, load_food_composition
from app.knowledge.datasets import load_food_catalog
from app.main import create_app
from app.schemas.response import (
    MealNutrients,
    PlanIngredient,
    PlanMeal,
    RecommendationResponse,
    ValidPlanResponse,
)
from app.services.nutrition import NutritionCalculator

FIXTURE = Path(__file__).parent / "fixtures" / "recommendation_request.json"


@pytest.fixture
def calculator():
    return NutritionCalculator(load_food_composition(), load_food_catalog())


def ingredient(food_id, quantity, unit="g"):
    return PlanIngredient(food_id=food_id, label=food_id, quantity=quantity, unit=unit)


def meal(*ingredients):
    return PlanMeal(slot="lunch", title="Exemple synthétique", ingredients=list(ingredients))


def test_gram_aggregation_matches_released_usda_values(calculator):
    estimate = calculator.estimate(meal(ingredient("F007", 80), ingredient("F006", 50)))

    assert estimate.status == "complete"
    assert estimate.coverage_fraction == 1
    assert estimate.totals.model_dump() == {
        "energy_kcal": 41.8,
        "protein_g": 1.18,
        "fat_g": 0.29,
        "carbohydrate_g": 9.61,
        "fiber_g": 2.84,
        "sodium_mg": 57.7,
    }
    assert [source.fdc_id for source in estimate.sources] == [170393, 170457]
    assert all(source.form == "raw" for source in estimate.sources)


@pytest.mark.parametrize(
    ("food_id", "quantity", "unit", "grams", "energy", "fdc_portion_id"),
    [
        ("F011", 15, "ml", 13.5, 119.34, 88667),
        ("F013", 1, "portion", 50, 71.5, 88374),
    ],
)
def test_portions_and_volume_use_food_specific_mass(
    calculator, food_id, quantity, unit, grams, energy, fdc_portion_id
):
    estimate = calculator.estimate(meal(ingredient(food_id, quantity, unit)))

    assert estimate.status == "complete"
    assert estimate.totals.energy_kcal == energy
    assert estimate.sources[0].grams_used == grams
    assert estimate.sources[0].conversion.fdc_portion_id == fdc_portion_id


def test_partial_coverage_reports_sources_and_no_totals(calculator):
    estimate = calculator.estimate(meal(ingredient("F007", 100), ingredient("F012", 100)))

    assert estimate.status == "partial"
    assert estimate.documented_ingredients == 1
    assert estimate.total_ingredients == 2
    assert estimate.coverage_fraction == 0.5
    assert estimate.totals is None
    assert estimate.sources[0].food_id == "F007"
    assert estimate.uncovered[0].model_dump() == {"food_id": "F012", "reason": "missing_composition"}


def test_no_documented_ingredients_has_zero_coverage_and_no_totals(calculator):
    estimate = calculator.estimate(meal(ingredient("F012", 100)))

    assert estimate.status == "unavailable"
    assert estimate.coverage_fraction == 0
    assert estimate.sources == []
    assert estimate.totals is None


def test_missing_volume_conversion_does_not_invent_a_density():
    data = load_food_composition().model_dump()
    oil = next(entry for entry in data["foods"] if entry["food_id"] == "F011")
    oil["conversion"] = None
    calculator = NutritionCalculator(FoodComposition.model_validate(data), load_food_catalog())

    estimate = calculator.estimate(meal(ingredient("F011", 15, "ml")))

    assert estimate.status == "unavailable"
    assert estimate.totals is None
    assert estimate.uncovered[0].reason == "missing_conversion"


def test_composition_id_must_exist_in_the_catalogue():
    data = load_food_composition().model_dump()
    data["foods"][0]["food_id"] = "UNKNOWN"

    with pytest.raises(ValueError, match="unknown catalogue food"):
        NutritionCalculator(FoodComposition.model_validate(data), load_food_catalog())


def test_nutrients_rejects_inconsistent_coverage(calculator):
    estimate = calculator.estimate(meal(ingredient("F007", 100))).model_dump()
    estimate["coverage_fraction"] = 0.5

    with pytest.raises(ValidationError, match="Coverage fraction must match"):
        MealNutrients.model_validate(estimate)


def test_meal_rejects_estimates_for_different_ingredients(calculator):
    estimate = calculator.estimate(meal(ingredient("F007", 100)))

    with pytest.raises(ValidationError, match="coverage must describe the meal ingredients"):
        PlanMeal(
            slot="lunch", title="Exemple", ingredients=[ingredient("F006", 100)], nutrients=estimate
        )


@pytest.fixture
def anyio_backend():
    return "asyncio"


@pytest.mark.anyio
async def test_demo_exposes_source_backed_complete_and_partial_estimates():
    settings = Settings(
        _env_file=None, app_env="test", llm_provider="mock",
        synthetic_demo_enabled=True, synthetic_data_only=True,
    )
    app = create_app(settings, clock=lambda: datetime(2026, 12, 8, tzinfo=timezone.utc))
    payload = json.loads(FIXTURE.read_text(encoding="utf-8"))
    async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as client:
        response = await client.post("/api/v1/nutrition/recommend", json=payload)

    assert response.status_code == 200
    plan = TypeAdapter(RecommendationResponse).validate_json(response.content)
    assert isinstance(plan, ValidPlanResponse)
    estimates = [meal.nutrients for day in plan.days for meal in day.meals]
    assert all(estimate is not None for estimate in estimates)
    assert any(estimate.status == "complete" and estimate.totals is not None for estimate in estimates)
    assert any(estimate.status == "partial" and estimate.totals is None for estimate in estimates)
    assert all(
        source.source_id == "USDA_FDC_SR_LEGACY"
        for estimate in estimates for source in estimate.sources
    )
