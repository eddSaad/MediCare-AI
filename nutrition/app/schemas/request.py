from datetime import datetime
from typing import Annotated, Literal, Self

from pydantic import (
    AwareDatetime,
    BaseModel,
    ConfigDict,
    Field,
    StringConstraints,
    field_validator,
    model_validator,
)

DataMode = Literal["synthetic", "real"]
PlanType = Literal["advice", "daily", "weekly"]
ScreeningAnswer = Literal["yes", "no", "unknown"]
Objective = Literal[
    "BALANCED",
    "PREVENTION",
    "WEIGHT_MAINTENANCE",
    "WEIGHT_LOSS",
    "GLYCEMIC_SUPPORT",
    "CARDIOVASCULAR_SUPPORT",
]
Code = Annotated[str, StringConstraints(pattern=r"^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")]


class RequestModel(BaseModel):
    model_config = ConfigDict(
        extra="forbid", strict=True, allow_inf_nan=False, hide_input_in_errors=True
    )


class PatientContext(RequestModel):
    age: int = Field(ge=18, le=80)
    gender: Literal["MALE", "FEMALE"] | None = None
    height_cm: float | None = Field(default=None, ge=100, le=250)
    weight_kg: float | None = Field(default=None, ge=30, le=300)
    bmi: float | None = Field(default=None, gt=0)
    hba1c_percent: float | None = Field(default=None, ge=3, le=20)
    fasting_glucose_mg_dl: float | None = Field(default=None, ge=40, le=600)

    @property
    def calculated_bmi(self) -> float | None:
        if self.height_cm is None or self.weight_kg is None:
            return None
        return round(self.weight_kg / (self.height_cm / 100) ** 2, 2)

    @model_validator(mode="after")
    def validate_supplied_bmi(self) -> Self:
        if self.bmi is None:
            return self
        calculated_bmi = self.calculated_bmi
        if calculated_bmi is None:
            raise ValueError("bmi requires both height_cm and weight_kg")
        if abs(self.bmi - calculated_bmi) > 0.1:
            raise ValueError("bmi is inconsistent with height_cm and weight_kg")
        return self


class AssessmentSnapshot(RequestModel):
    source: Literal["synthetic", "static", "remote"]
    preview: bool
    risk_label: Literal["LOW", "MEDIUM", "HIGH"] | None = None
    probability: float | None = Field(default=None, ge=0, le=1)
    model_name: str | None = Field(default=None, min_length=1)
    model_version: str | None = Field(default=None, min_length=1)
    assessed_at: AwareDatetime | None = None

    @field_validator("assessed_at", mode="before")
    @classmethod
    def parse_iso_timestamp(cls, value: object) -> object:
        if isinstance(value, str):
            return datetime.fromisoformat(value)
        return value


class Screening(RequestModel):
    diagnosed_diabetes: ScreeningAnswer
    pregnancy: ScreeningAnswer
    kidney_disease: ScreeningAnswer
    eating_disorder: ScreeningAnswer
    hypoglycemia_risk_medication: ScreeningAnswer
    concerning_symptoms: ScreeningAnswer
    other_medical_condition: ScreeningAnswer


class NutritionProfile(RequestModel):
    objectives: list[Objective] = Field(default_factory=list)
    allergy_status: Literal["NONE", "DECLARED", "UNKNOWN"] = "UNKNOWN"
    allergies: list[Code] = Field(default_factory=list)
    dietary_restrictions: list[Code] = Field(default_factory=list)
    disliked_foods: list[Code] = Field(default_factory=list)
    budget_level: Literal["LOW", "MEDIUM", "HIGH", "UNSPECIFIED"] = "UNSPECIFIED"
    budget_mad: float | None = Field(default=None, gt=0)
    cuisine: Code | None = None
    cooking_time_minutes: int | None = Field(default=None, ge=0, le=180)
    meals_per_day: int = Field(default=3, ge=3, le=4)
    screening: Screening | None = None

    @model_validator(mode="after")
    def validate_allergy_declaration(self) -> Self:
        if self.allergy_status == "DECLARED" and not self.allergies:
            raise ValueError("DECLARED allergy_status requires at least one allergy")
        if self.allergy_status == "NONE" and self.allergies:
            raise ValueError("NONE allergy_status requires an empty allergy list")
        return self


class RecommendationRequest(RequestModel):
    schema_version: Literal["1.0"]
    request_id: Code
    data_mode: DataMode
    language: Literal["fr"] = "fr"
    plan_type: PlanType
    patient: PatientContext | None = None
    assessment: AssessmentSnapshot | None = None
    nutrition_profile: NutritionProfile | None = None

    @model_validator(mode="after")
    def validate_plan_context(self) -> Self:
        if self.plan_type == "advice":
            return self
        if self.patient is None or self.nutrition_profile is None:
            raise ValueError("daily and weekly plans require patient and nutrition_profile")
        if not self.nutrition_profile.objectives:
            raise ValueError("daily and weekly plans require at least one objective")
        if self.nutrition_profile.screening is None:
            raise ValueError("daily and weekly plans require screening")
        return self
