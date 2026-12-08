from pathlib import Path
from typing import Annotated, Literal, Self

from pydantic import BaseModel, ConfigDict, Field, HttpUrl, StringConstraints, model_validator

from app.schemas.request import Code
from app.schemas.response import IngredientUnit

DATA_DIRECTORY = Path(__file__).resolve().parent
Text = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1)]
DemoQuantity = Annotated[float, Field(gt=0, allow_inf_nan=False)]
Allergen = Literal[
    "MILK", "EGG", "FISH", "CRUSTACEAN_SHELLFISH", "TREE_NUT",
    "PEANUT", "WHEAT", "SOY", "SESAME",
]


class DatasetModel(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)


class Food(DatasetModel):
    food_id: Code
    name_fr: Text
    synonyms: list[Text] = Field(min_length=1)
    category: Literal[
        "grain", "legume", "vegetable", "fruit", "fat", "fish",
        "egg", "dairy", "meat", "nut_or_seed",
    ]
    allergens: list[Allergen]
    vegetarian: bool
    vegan: bool
    halal_status: Literal["candidate", "requires_verification"]
    units: list[IngredientUnit] = Field(min_length=1)
    demo_max_quantity_by_unit: dict[IngredientUnit, DemoQuantity] = Field(default_factory=dict)
    availability_ma: Literal["common", "variable"]
    budget_band: Literal["lower_cost_candidate", "variable"]

    @model_validator(mode="after")
    def validate_food(self) -> Self:
        if self.vegan and not self.vegetarian:
            raise ValueError("A vegan ingredient must also be vegetarian")
        if self.demo_max_quantity_by_unit and set(self.demo_max_quantity_by_unit) != set(self.units):
            raise ValueError("Demo portion limits must cover exactly the allowed units")
        return self


class FoodCatalog(DatasetModel):
    catalog_version: Literal["1.0", "1.1"]
    foods: list[Food] = Field(min_length=1)

    @model_validator(mode="after")
    def validate_catalog(self) -> Self:
        ids = {food.food_id for food in self.foods}
        if len(ids) != len(self.foods):
            raise ValueError("Food identifiers must be unique")
        if self.catalog_version == "1.1" and any(not food.demo_max_quantity_by_unit for food in self.foods):
            raise ValueError("Catalogue 1.1 requires demo portion limits for every food")
        return self


class AdviceSource(DatasetModel):
    source_id: Code
    title: Text
    url: HttpUrl
    publisher: Text


class AdviceCard(DatasetModel):
    advice_id: Code
    source_id: Code
    tags: list[Code] = Field(min_length=1)
    text_fr: Text


class StaticAdvice(DatasetModel):
    knowledge_version: Literal["1.0"]
    language: Literal["fr"]
    population: Literal["general_adult"]
    review_status: Literal["awaiting_professional_review"]
    sources: list[AdviceSource] = Field(min_length=1)
    advice: list[AdviceCard] = Field(min_length=1)

    @model_validator(mode="after")
    def validate_ids_and_references(self) -> Self:
        source_ids = {source.source_id for source in self.sources}
        advice_ids = {card.advice_id for card in self.advice}
        if len(source_ids) != len(self.sources) or len(advice_ids) != len(self.advice):
            raise ValueError("Source and advice identifiers must be unique")
        if any(card.source_id not in source_ids for card in self.advice):
            raise ValueError("Advice references an unknown source")
        return self


def load_food_catalog() -> FoodCatalog:
    return FoodCatalog.model_validate_json((DATA_DIRECTORY / "food_catalog.json").read_bytes())


def load_static_advice() -> StaticAdvice:
    return StaticAdvice.model_validate_json((DATA_DIRECTORY / "healthy_eating.json").read_bytes())
