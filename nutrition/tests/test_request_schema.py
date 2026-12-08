import json
from pathlib import Path

import pytest
from pydantic import ValidationError

from app.schemas.request import RecommendationRequest

FIXTURE = Path(__file__).parent / "fixtures" / "recommendation_request.json"


@pytest.fixture
def payload():
    return json.loads(FIXTURE.read_text(encoding="utf-8"))


def test_weekly_request_accepts_the_fixture(payload):
    request = RecommendationRequest.model_validate(payload)

    assert request.plan_type == "weekly"
    assert request.patient.calculated_bmi == 27.76
    assert request.assessment.preview is False
    assert request.nutrition_profile.screening.diagnosed_diabetes == "no"


def test_advice_can_omit_patient_profile_and_assessment(payload):
    for field in ("patient", "nutrition_profile", "assessment"):
        del payload[field]
    payload["plan_type"] = "advice"

    request = RecommendationRequest.model_validate(payload)

    assert request.patient is None
    assert request.nutrition_profile is None
    assert request.assessment is None


def test_missing_assessment_and_unknown_screening_are_preserved(payload):
    payload["assessment"] = None
    payload["nutrition_profile"]["screening"]["kidney_disease"] = "unknown"

    request = RecommendationRequest.model_validate(payload)

    assert request.assessment is None
    assert request.nutrition_profile.screening.kidney_disease == "unknown"


@pytest.mark.parametrize(
    ("section", "field", "value", "location"),
    [
        (None, "plan_type", "monthly", ("plan_type",)),
        (None, "user_id", "synthetic-user", ("user_id",)),
        ("patient", "email", "synthetic@example.test", ("patient", "email")),
        ("patient", "age", "42", ("patient", "age")),
        ("patient", "height_cm", True, ("patient", "height_cm")),
        ("patient", "bmi", 35.0, ("patient",)),
        ("assessment", "preview", "false", ("assessment", "preview")),
        ("assessment", "probability", 1.1, ("assessment", "probability")),
        ("assessment", "probability", float("nan"), ("assessment", "probability")),
        ("assessment", "probability", float("inf"), ("assessment", "probability")),
        ("assessment", "assessed_at", "2026-12-07T00:00:00", ("assessment", "assessed_at")),
        ("assessment", "assessed_at", 1796601600, ("assessment", "assessed_at")),
        ("nutrition_profile", "budget_mad", 0, ("nutrition_profile", "budget_mad")),
        ("nutrition_profile", "meals_per_day", 3.0, ("nutrition_profile", "meals_per_day")),
        ("nutrition_profile", "allergies", [], ("nutrition_profile",)),
        ("nutrition_profile", "screening", None, ()),
    ],
)
def test_invalid_request_is_rejected(payload, section, field, value, location):
    target = payload if section is None else payload[section]
    target[field] = value

    with pytest.raises(ValidationError) as error:
        RecommendationRequest.model_validate(payload)

    assert error.value.errors()[0]["loc"] == location
