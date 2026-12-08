from pydantic import Field

from app.providers.base import GenerationContext
from app.schemas.request import Code
from app.schemas.response import (
    IngredientUnit,
    MealSlot,
    PlanDay,
    PlanIngredient,
    PlanMeal,
    ResponseModel,
)
from app.validators.constraints import CandidateSelection, require_candidate_food

SLOT_LABELS = {
    "breakfast": "Petit-déjeuner",
    "lunch": "Déjeuner",
    "dinner": "Dîner",
    "snack": "Collation",
}


class DraftIngredient(ResponseModel):
    food_id: Code
    quantity: float = Field(gt=0, allow_inf_nan=False)
    unit: IngredientUnit


class DraftMeal(ResponseModel):
    slot: MealSlot
    ingredients: list[DraftIngredient] = Field(min_length=1, max_length=8)


class DraftDay(ResponseModel):
    day: int = Field(ge=1, le=7)
    meals: list[DraftMeal] = Field(min_length=3, max_length=4)


class DraftPlan(ResponseModel):
    days: list[DraftDay] = Field(min_length=1, max_length=7)


def validate_draft(
    raw: dict[str, object], context: GenerationContext, selection: CandidateSelection
) -> list[PlanDay]:
    draft = DraftPlan.model_validate(raw)
    if [day.day for day in draft.days] != list(range(1, context.day_count + 1)):
        raise ValueError("Provider output does not match the requested days")

    days = []
    for day in draft.days:
        meals = []
        if len(day.meals) != len(context.slots) or {meal.slot for meal in day.meals} != set(context.slots):
            raise ValueError("Provider output does not match the requested meal slots")

        for meal in day.meals:
            ingredients = []
            if len({item.food_id for item in meal.ingredients}) != len(meal.ingredients):
                raise ValueError("Provider output repeats an ingredient within a meal")
            for item in meal.ingredients:
                food = require_candidate_food(selection, item.food_id, item.unit)
                maximum = food.demo_max_quantity_by_unit.get(item.unit)
                if maximum is not None and item.quantity > maximum:
                    raise ValueError("Provider quantity exceeds the demo limit for this food and unit")
                ingredients.append(
                    PlanIngredient(
                        food_id=food.food_id,
                        label=food.name_fr,
                        quantity=item.quantity,
                        unit=item.unit,
                    )
                )
            meals.append(PlanMeal(slot=meal.slot, title=SLOT_LABELS[meal.slot], ingredients=ingredients))
        days.append(PlanDay(day=day.day, meals=meals))
    return days
