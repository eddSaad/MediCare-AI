from dataclasses import dataclass
from typing import Protocol

from app.schemas.response import IngredientUnit, MealSlot


@dataclass(frozen=True)
class CandidateIngredient:
    food_id: str
    units: tuple[IngredientUnit, ...]


@dataclass(frozen=True)
class GenerationContext:
    day_count: int
    slots: tuple[MealSlot, ...]
    candidates: tuple[CandidateIngredient, ...]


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
