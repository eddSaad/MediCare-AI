import json

import pytest
from pydantic import TypeAdapter, ValidationError

from app.schemas.response import (
    ErrorResponse,
    GeneralOnlyResponse,
    RecommendationResponse,
    ReferredResponse,
    ValidPlanResponse,
)

response_adapter = TypeAdapter(RecommendationResponse)


def plan_day(number, *, snack=False):
    slots = ["breakfast", "lunch", "dinner"]
    if snack:
        slots.append("snack")

    return {
        "day": number,
        "meals": [
            {
                "slot": slot,
                "title": "Exemple synthétique",
                "ingredients": [
                    {"food_id": "F001", "label": "Aliment de test", "quantity": 1, "unit": "portion"}
                ],
            }
            for slot in slots
        ],
    }


@pytest.fixture
def result():
    return {
        "schema_version": "1.0",
        "request_id": "demo-001",
        "plan_type": "daily",
        "language": "fr",
        "metadata": {
            "provider": "mock",
            "model": "fixture-v1",
            "engine_version": "0.1.0",
            "rules_version": "1.0",
            "prompt_version": "1.0",
            "knowledge_version": "1.0",
            "catalog_version": "1.0",
            "generated_at": "2026-12-07T00:00:00Z",
        },
    }


def parse_response(payload):
    return response_adapter.validate_json(json.dumps(payload))


def test_valid_daily_response_has_three_main_meals(result):
    response = parse_response({**result, "status": "VALID", "days": [plan_day(1)]})

    assert isinstance(response, ValidPlanResponse)
    assert len(response.days[0].meals) == 3
    assert response.days[0].meals[0].nutrients is None


def test_valid_weekly_response_allows_four_meals_per_day(result):
    days = [plan_day(number, snack=True) for number in range(1, 8)]
    response = parse_response({**result, "status": "VALID", "plan_type": "weekly", "days": days})

    assert isinstance(response, ValidPlanResponse)
    assert len(response.days) == 7
    assert all(len(day.meals) == 4 for day in response.days)


def test_general_advice_defaults_to_no_days(result):
    response = parse_response(
        {**result, "status": "GENERAL_ONLY", "plan_type": "advice", "recommendations": ["Conseil test"]}
    )

    assert isinstance(response, GeneralOnlyResponse)
    assert response.model_dump(mode="json")["days"] == []


def test_advice_can_return_a_referral_without_a_plan(result):
    response = parse_response(
        {**result, "status": "REFERRED", "plan_type": "advice", "reason_codes": ["SAF-05"]}
    )

    assert isinstance(response, ReferredResponse)
    assert response.reason_codes == ["SAF-05"]
    assert response.days == []


@pytest.mark.parametrize(
    ("overrides", "location"),
    [
        ({"status": "UNSUPPORTED"}, ()),
        ({"plan_type": "advice"}, ("VALID", "plan_type")),
        ({"plan_type": "weekly"}, ("VALID",)),
        ({"days": [plan_day(2)]}, ("VALID",)),
        (
            {"plan_type": "weekly", "days": [plan_day(1, snack=True), *[plan_day(i) for i in range(2, 8)]]},
            ("VALID",),
        ),
        ({"status": "GENERAL_ONLY", "recommendations": ["Conseil test"]}, ("GENERAL_ONLY", "days")),
        ({"status": "REFERRED", "days": []}, ("REFERRED", "reason_codes")),
        ({"status": "REFERRED", "reason_codes": ["SAF-05"]}, ("REFERRED", "days")),
    ],
)
def test_invalid_response_variants_are_rejected(result, overrides, location):
    payload = {**result, "status": "VALID", "days": [plan_day(1)], **overrides}

    with pytest.raises(ValidationError) as error:
        parse_response(payload)

    assert error.value.errors()[0]["loc"] == location


def test_duplicate_meal_slots_are_rejected(result):
    day = plan_day(1)
    day["meals"][2]["slot"] = "breakfast"

    with pytest.raises(ValidationError, match="breakfast, lunch and dinner once each"):
        parse_response({**result, "status": "VALID", "days": [day]})


@pytest.mark.parametrize(("field", "value"), [("quantity", 0), ("unit", "unknown")])
def test_invalid_ingredient_is_rejected(result, field, value):
    day = plan_day(1)
    day["meals"][0]["ingredients"][0][field] = value

    with pytest.raises(ValidationError) as error:
        parse_response({**result, "status": "VALID", "days": [day]})

    assert error.value.errors()[0]["loc"][-1] == field


def test_response_schema_discriminates_on_status():
    schema = response_adapter.json_schema()

    assert schema["discriminator"]["propertyName"] == "status"
    assert set(schema["discriminator"]["mapping"]) == {"VALID", "GENERAL_ONLY", "REFERRED"}


def test_error_response_matches_section_15():
    payload = {
        "error": {
            "code": "validation_error",
            "message": "Profil incomplet",
            "details": [
                {"field": "allergy_status", "rule": "required", "message": "Confirmez vos allergies."}
            ],
        }
    }

    response = ErrorResponse.model_validate(payload)

    assert response.model_dump(mode="json", exclude_none=True) == payload


def test_unknown_error_code_is_rejected():
    with pytest.raises(ValidationError) as error:
        ErrorResponse.model_validate({"error": {"code": "something_failed", "message": "Erreur"}})

    assert error.value.errors()[0]["loc"] == ("error", "code")
