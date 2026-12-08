from dataclasses import dataclass
from typing import Protocol, Self

from app.knowledge.datasets import Food
from app.schemas.response import IngredientUnit, MealSlot


@dataclass(frozen=True)
class CandidateIngredient:
    food_id: str
    units: tuple[IngredientUnit, ...]
    name_fr: str
    category: str
    budget_band: str
    demo_max_quantity_by_unit: dict[IngredientUnit, float]

    @classmethod
    def from_food(cls, food: Food) -> Self:
        return cls(
            food_id=food.food_id,
            units=tuple(food.units),
            name_fr=food.name_fr,
            category=food.category,
            budget_band=food.budget_band,
            demo_max_quantity_by_unit=food.demo_max_quantity_by_unit.copy(),
        )


@dataclass(frozen=True)
class GenerationPreferences:
    cuisine: str | None
    budget_level: str
    cooking_time_minutes: int | None


@dataclass(frozen=True)
class GenerationContext:
    day_count: int
    slots: tuple[MealSlot, ...]
    candidates: tuple[CandidateIngredient, ...]
    preferences: GenerationPreferences | None = None


class ProviderUnavailable(Exception):
    pass


class InvalidProviderOutput(ValueError):
    pass


class RecommendationProvider(Protocol):
    name: str
    model: str

    async def generate(
        self, context: GenerationContext, schema: dict[str, object]
    ) -> dict[str, object]: ...
