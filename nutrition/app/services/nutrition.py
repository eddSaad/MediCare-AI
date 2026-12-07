import math

from app.knowledge.composition import FoodComposition
from app.knowledge.datasets import FoodCatalog
from app.schemas.response import (
    CompositionEvidence,
    MealNutrients,
    NutrientAmounts,
    PlanDay,
    PlanMeal,
    UncoveredIngredient,
)


class NutritionCalculator:
    def __init__(self, composition: FoodComposition, catalogue: FoodCatalog) -> None:
        units_by_food = {food.food_id: food.units for food in catalogue.foods}
        for record in composition.foods:
            units = units_by_food.get(record.food_id)
            if units is None:
                raise ValueError("Composition references an unknown catalogue food")
            if record.conversion is not None and record.conversion.unit not in units:
                raise ValueError("Composition conversion does not match the catalogue unit")

        self._records = {record.food_id: record for record in composition.foods}
        self._source_id = composition.source_id
        self._composition_version = composition.composition_version

    def estimate(self, meal: PlanMeal) -> MealNutrients:
        sources = []
        uncovered = []
        values = {field: [] for field in NutrientAmounts.model_fields}

        for ingredient in meal.ingredients:
            record = self._records.get(ingredient.food_id)
            if record is None:
                uncovered.append(
                    UncoveredIngredient(food_id=ingredient.food_id, reason="missing_composition")
                )
                continue

            conversion = None
            grams = ingredient.quantity
            if ingredient.unit != "g":
                conversion = record.conversion
                if conversion is None or conversion.unit != ingredient.unit:
                    uncovered.append(
                        UncoveredIngredient(food_id=ingredient.food_id, reason="missing_conversion")
                    )
                    continue
                grams = ingredient.quantity / conversion.reference_quantity * conversion.reference_grams

            sources.append(
                CompositionEvidence(
                    source_id=self._source_id,
                    food_id=record.food_id,
                    fdc_id=record.fdc_id,
                    source_label=record.source_label,
                    form=record.form,
                    grams_used=grams,
                    conversion=conversion,
                )
            )

            factor = grams / 100
            for field in values:
                values[field].append(getattr(record.per_100_g, field) * factor)

        totals = None
        if not uncovered:
            status = "complete"
            try:
                totals = NutrientAmounts.model_validate({
                    field: round(math.fsum(amounts), 2) for field, amounts in values.items()
                })
            except OverflowError:
                raise ValueError("Nutrient estimate exceeds the numeric range") from None
        else:
            status = "partial" if sources else "unavailable"

        ingredient_count = len(meal.ingredients)
        return MealNutrients(
            composition_version=self._composition_version,
            status=status,
            documented_ingredients=len(sources),
            total_ingredients=ingredient_count,
            coverage_fraction=len(sources) / ingredient_count,
            totals=totals,
            sources=sources,
            uncovered=uncovered,
        )

    def enrich(self, days: list[PlanDay]) -> list[PlanDay]:
        return [
            PlanDay(
                day=day.day,
                meals=[
                    PlanMeal(
                        **meal.model_dump(exclude={"nutrients"}),
                        nutrients=self.estimate(meal),
                    )
                    for meal in day.meals
                ],
            )
            for day in days
        ]
