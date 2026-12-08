from enum import Enum
from uuid import UUID
from pydantic import BaseModel, ConfigDict, Field, model_validator


# -------------------------
# Enums
# -------------------------

class Gender(str, Enum):
    MALE = "male"
    FEMALE = "female"


class EducationLevel(str, Enum):
    LESS_THAN_PRIMARY = "less_than_primary"
    PRIMARY_SCHOOL = "primary_school"
    MIDDLE_SCHOOL = "middle_school"
    HIGH_SCHOOL_INCOMPLETE = "high_school_incomplete"
    BACCALAUREAT = "baccalaureat"
    UNIVERSITY_INCOMPLETE_OR_SHORT_CYCLE = "university_incomplete_or_short_cycle"
    UNIVERSITY_DEGREE = "university_degree"


class YesNo(str, Enum):
    YES = "yes"
    NO = "no"


class CurrentSmoking(str, Enum):
    EVERY_DAY = "every_day"
    SOME_DAYS = "some_days"
    NOT_AT_ALL = "not_at_all"


class ActivityUnit(str, Enum):
    DAY = "day"
    WEEK = "week"
    MONTH = "month"
    YEAR = "year"


# -------------------------
# Prediction request
# -------------------------

class PredictionRequest(BaseModel):

    model_config = ConfigDict(extra="forbid")

    age: int = Field(ge=18, le=80)
    gender: Gender
    education_level: EducationLevel

    height_cm: float = Field(gt=0)
    weight_kg: float = Field(gt=0)
    waist_cm: float = Field(gt=0)
    hip_cm: float = Field(gt=0)

    told_high_blood_pressure: YesNo
    told_high_cholesterol: YesNo
    taking_cholesterol_medication: YesNo

    sleep_hours: float = Field(gt=0, le=24)

    ever_smoked: YesNo
    current_smoking: CurrentSmoking | None = None

    vigorous_activity_frequency: int = Field(ge=0)
    vigorous_activity_unit: ActivityUnit | None = None
    vigorous_activity_minutes: float | None = None

    hba1c: float = Field(ge=3.0, le=20.0)
    fasting_glucose: float = Field(ge=40, le=600)

    # -------------------------
    # Conditional validation
    # -------------------------

    @model_validator(mode="after")
    def validate_conditional_fields(self):

        provided = self.model_fields_set

        # Smoking conditions
        if self.ever_smoked == YesNo.YES:
            if (
                "current_smoking" not in provided
                or self.current_smoking is None
            ):
                raise ValueError(
                    "current_smoking is required when ever_smoked is yes"
                )

        elif "current_smoking" in provided:
            raise ValueError(
                "current_smoking must be absent when ever_smoked is no"
            )

        # Vigorous activity conditions
        if self.vigorous_activity_frequency > 0:

            if (
                "vigorous_activity_unit" not in provided
                or self.vigorous_activity_unit is None
            ):
                raise ValueError(
                    "vigorous_activity_unit is required when frequency > 0"
                )

            if (
                "vigorous_activity_minutes" not in provided
                or self.vigorous_activity_minutes is None
            ):
                raise ValueError(
                    "vigorous_activity_minutes is required when frequency > 0"
                )

            if self.vigorous_activity_minutes <= 0:
                raise ValueError(
                    "vigorous_activity_minutes must be greater than 0"
                )

        else:
            if "vigorous_activity_unit" in provided:
                raise ValueError(
                    "vigorous_activity_unit must be absent when frequency is 0"
                )

            if "vigorous_activity_minutes" in provided:
                raise ValueError(
                    "vigorous_activity_minutes must be absent when frequency is 0"
                )

        return self

class PredictionResponse(BaseModel):
    prediction_id: UUID
    model_name: str
    model_version: str
    risk_label: str
    probability: float = Field(ge=0, le=1)