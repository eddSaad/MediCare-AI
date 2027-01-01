import math
from collections import Counter
from typing import Annotated, Literal, Self

from pydantic import AwareDatetime, BaseModel, ConfigDict, Field, StringConstraints, model_validator

from app.schemas.request import Code, DataMode, PlanType

Text = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1)]
MealSlot = Literal["breakfast", "lunch", "dinner", "snack"]
IngredientUnit = Literal["g", "ml", "portion"]
ResponseErrorCode = Literal[
    "invalid_request",
    "validation_error",
    "unauthorized",
    "account_disabled",
    "not_found",
    "profile_version_conflict",
    "duplicate_request",
    "rate_limited",
    "nutrition_invalid_output",
    "nutrition_unavailable",
    "nutrition_timeout",
]

MAIN_MEAL_SLOTS = frozenset({"breakfast", "lunch", "dinner"})


class ResponseModel(BaseModel):
    model_config = ConfigDict(
        extra="forbid", strict=True, allow_inf_nan=False, hide_input_in_errors=True
    )


class PlanIngredient(ResponseModel):
    food_id: Code
    label: Text
    quantity: float = Field(gt=0)
    unit: IngredientUnit


class NutrientAmounts(ResponseModel):
    energy_kcal: float = Field(ge=0)
    protein_g: float = Field(ge=0)
    fat_g: float = Field(ge=0)
    carbohydrate_g: float = Field(ge=0)
    fiber_g: float = Field(ge=0)
    sodium_mg: float = Field(ge=0)


class MassConversion(ResponseModel):
    unit: Literal["ml", "portion"]
    reference_quantity: float = Field(gt=0)
    reference_grams: float = Field(gt=0)
    fdc_portion_id: int = Field(gt=0)
    description: Text


class CompositionEvidence(ResponseModel):
    source_id: Literal["USDA_FDC_SR_LEGACY"]
    food_id: Code
    fdc_id: int = Field(gt=0)
    source_label: Text
    form: Literal["raw", "dry", "oil"]
    grams_used: float = Field(gt=0)
    conversion: MassConversion | None = None


class UncoveredIngredient(ResponseModel):
    food_id: Code
    reason: Literal["missing_composition", "missing_conversion"]


class MealNutrients(ResponseModel):
    composition_version: Literal["1.0"]
    status: Literal["complete", "partial", "unavailable"]
    documented_ingredients: int = Field(ge=0)
    total_ingredients: int = Field(gt=0)
    coverage_fraction: float = Field(ge=0, le=1)
    totals: NutrientAmounts | None
    sources: list[CompositionEvidence]
    uncovered: list[UncoveredIngredient]

    @model_validator(mode="after")
    def validate_coverage(self) -> Self:
        if len(self.sources) != self.documented_ingredients:
            raise ValueError("Documented ingredients must match the source count")
        if len(self.sources) + len(self.uncovered) != self.total_ingredients:
            raise ValueError("Source and uncovered counts must match ingredient count")
        expected_fraction = self.documented_ingredients / self.total_ingredients
        if not math.isclose(self.coverage_fraction, expected_fraction, abs_tol=1e-9):
            raise ValueError("Coverage fraction must match the ingredient counts")

        if self.documented_ingredients == self.total_ingredients:
            if self.status != "complete" or self.totals is None:
                raise ValueError("Complete coverage requires totals")
        else:
            expected_status = "partial" if self.documented_ingredients else "unavailable"
            if self.status != expected_status or self.totals is not None:
                raise ValueError("Incomplete coverage requires no totals")
        return self


class PlanMeal(ResponseModel):
    slot: MealSlot
    title: Text
    ingredients: list[PlanIngredient] = Field(min_length=1)
    preparation: Text | None = None
    nutrients: MealNutrients | None = None

    @model_validator(mode="after")
    def validate_nutrient_ingredients(self) -> Self:
        if self.nutrients is not None:
            estimates = Counter(
                evidence.food_id for evidence in [*self.nutrients.sources, *self.nutrients.uncovered]
            )
            if estimates != Counter(ingredient.food_id for ingredient in self.ingredients):
                raise ValueError("Nutrient coverage must describe the meal ingredients")
        return self


class PlanDay(ResponseModel):
    day: int = Field(ge=1, le=7)
    meals: list[PlanMeal] = Field(min_length=3, max_length=4)

    @model_validator(mode="after")
    def validate_slots(self) -> Self:
        slots = {meal.slot for meal in self.meals}
        if len(slots) != len(self.meals) or not MAIN_MEAL_SLOTS.issubset(slots):
            raise ValueError("Meals must include breakfast, lunch and dinner once each")
        return self


class RecommendationMetadata(ResponseModel):
    provider: Text
    model: Text
    engine_version: Text
    rules_version: Text
    prompt_version: Text
    knowledge_version: Text
    catalog_version: Text
    generated_at: AwareDatetime
    data_mode: DataMode = "synthetic"


class RecommendationResult(ResponseModel):
    schema_version: Literal["1.0"]
    request_id: Code
    plan_type: PlanType
    language: Literal["fr"]
    recommendations: list[Text] = Field(default_factory=list)
    warnings: list[Text] = Field(default_factory=list)
    source_ids: list[Code] = Field(default_factory=list)
    metadata: RecommendationMetadata


class ValidPlanResponse(RecommendationResult):
    status: Literal["VALID"]
    plan_type: Literal["daily", "weekly"]
    days: list[PlanDay] = Field(min_length=1, max_length=7)

    @model_validator(mode="after")
    def validate_plan_shape(self) -> Self:
        day_count = 1 if self.plan_type == "daily" else 7
        if [day.day for day in self.days] != list(range(1, day_count + 1)):
            raise ValueError("Plan days must be complete and numbered consecutively")
        meals_per_day = len(self.days[0].meals)
        if any(len(day.meals) != meals_per_day for day in self.days):
            raise ValueError("Every day must have the same number of meals")
        return self


class GeneralOnlyResponse(RecommendationResult):
    status: Literal["GENERAL_ONLY"]
    recommendations: list[Text] = Field(min_length=1)
    days: list[PlanDay] = Field(default_factory=list, max_length=0)
    reason_codes: list[Code] = Field(default_factory=list)
    message: Text | None = None


class ReferredResponse(RecommendationResult):
    status: Literal["REFERRED"]
    recommendations: list[Text] = Field(default_factory=list, max_length=0)
    days: list[PlanDay] = Field(default_factory=list, max_length=0)
    reason_codes: list[Code] = Field(min_length=1)
    message: Text | None = None


RecommendationResponse = Annotated[
    ValidPlanResponse | GeneralOnlyResponse | ReferredResponse,
    Field(discriminator="status"),
]


class ErrorDetail(ResponseModel):
    field: Text
    rule: Text
    message: Text


class ErrorBody(ResponseModel):
    code: ResponseErrorCode
    message: Text
    details: list[ErrorDetail] | None = None


class ErrorResponse(ResponseModel):
    error: ErrorBody
