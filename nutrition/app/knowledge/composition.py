from typing import Literal, Self

from pydantic import Field, HttpUrl, model_validator

from app.knowledge.datasets import DATA_DIRECTORY, DatasetModel, Text
from app.schemas.request import Code
from app.schemas.response import MassConversion, NutrientAmounts


class FoodCompositionRecord(DatasetModel):
    food_id: Code
    fdc_id: int = Field(gt=0)
    source_label: Text
    form: Literal["raw", "dry", "oil"]
    per_100_g: NutrientAmounts
    conversion: MassConversion | None = None


class FoodComposition(DatasetModel):
    composition_version: Literal["1.0"]
    source_id: Literal["USDA_FDC_SR_LEGACY"]
    release: Literal["2018-04"]
    download_url: HttpUrl
    archive_sha256: str = Field(pattern=r"^[a-f0-9]{64}$")
    foods: list[FoodCompositionRecord] = Field(min_length=1)

    @model_validator(mode="after")
    def validate_unique_ids(self) -> Self:
        if len({food.food_id for food in self.foods}) != len(self.foods):
            raise ValueError("Composition food IDs must be unique")
        return self


def load_food_composition() -> FoodComposition:
    path = DATA_DIRECTORY / "food_composition.json"
    return FoodComposition.model_validate_json(path.read_bytes())
