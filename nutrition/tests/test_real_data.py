import json
from datetime import datetime, timezone
from pathlib import Path

import httpx
import pytest
from pydantic import ValidationError

from app.config import Settings
from app.knowledge.datasets import load_food_catalog
from app.main import create_app
from app.providers.mock import MockProvider
from app.services import recommendation
from app.validators.constraints import CandidateSelection

NOW = datetime(2026, 12, 8, tzinfo=timezone.utc)
ROUTE = "/api/v1/nutrition/recommend"
FIXTURE = Path(__file__).parent / "fixtures" / "recommendation_request.json"
FOODS = {food.food_id: food for food in load_food_catalog().foods}


@pytest.fixture
def anyio_backend():
    return "asyncio"


@pytest.fixture
def payload():
    body = json.loads(FIXTURE.read_text(encoding="utf-8"))
    body["data_mode"] = "real"
    body["patient"].update(hba1c_percent=5.4, fasting_glucose_mg_dl=92)
    body["assessment"].update(
        source="remote", risk_label="LOW", probability=0.12,
        model_name="diabetes_risk_model", model_version="1.0.0",
    )
    body["nutrition_profile"].update(dietary_restrictions=[], budget_level="MEDIUM")
    return body


def settings(**overrides):
    return Settings(_env_file=None, **{
        "app_env": "test", "synthetic_data_only": False, "real_data_enabled": True, **overrides,
    })


async def post(app, payload):
    async with app.router.lifespan_context(app):
        async with httpx.AsyncClient(transport=httpx.ASGITransport(app), base_url="http://test") as client:
            return await client.post(ROUTE, json=payload)


def real_app(provider=None, **overrides):
    return create_app(settings(**overrides), provider=provider, clock=lambda: NOW)


def food_ids(body):
    return [item["food_id"] for day in body["days"] for meal in day["meals"] for item in meal["ingredients"]]


def test_real_mode_is_off_by_default_and_needs_an_explicit_choice():
    assert Settings(_env_file=None, app_env="test").real_data_enabled is False
    with pytest.raises(ValidationError, match="SYNTHETIC_DATA_ONLY=false"):
        settings(synthetic_data_only=True)


@pytest.mark.anyio
async def test_synthetic_requests_need_their_own_setting(payload):
    payload["data_mode"] = "synthetic"

    response = await post(real_app(), payload)

    assert response.status_code == 422
    assert response.json()["error"]["details"][0]["rule"] == "real_only"


@pytest.mark.anyio
async def test_allergies_and_restrictions_change_the_weekly_plan(payload):
    peanut = (await post(real_app(), payload)).json()
    payload["nutrition_profile"].update(allergies=["MILK"], dietary_restrictions=["VEGETARIAN"])
    milk = (await post(real_app(), payload)).json()

    assert peanut["status"] == milk["status"] == "VALID"
    assert peanut["metadata"]["data_mode"] == "real"
    assert peanut["days"] != milk["days"]
    assert all("PEANUT" not in FOODS[food_id].allergens for food_id in food_ids(peanut))
    assert all("MILK" not in FOODS[food_id].allergens for food_id in food_ids(milk))
    assert all(FOODS[food_id].vegetarian for food_id in food_ids(milk))


@pytest.mark.anyio
async def test_a_plan_is_refused_when_an_allergen_passes_the_first_filter(payload, monkeypatch):
    # Break the first filter on purpose: the second check must not depend on it
    monkeypatch.setattr(
        recommendation, "select_candidates", lambda *_: CandidateSelection(tuple(FOODS.values()))
    )

    response = await post(real_app(), payload)

    assert response.status_code == 502
    assert response.json()["error"]["code"] == "nutrition_invalid_output"
    assert "PEANUT" not in response.text and "F016" not in response.text


@pytest.mark.anyio
@pytest.mark.parametrize(("path", "value", "status", "reason"), [
    ("assessment.risk_label", "HIGH", "GENERAL_ONLY", "HIGH_ASSESSMENT_RISK"),
    ("assessment.source", "static", "GENERAL_ONLY", "ASSESSMENT_PREVIEW"),
    ("assessment.source", "synthetic", "GENERAL_ONLY", "SYNTHETIC_DEMO_DISABLED"),
    ("nutrition_profile.screening.diagnosed_diabetes", "yes", "REFERRED", "DIAGNOSED_DIABETES"),
    ("patient.hba1c_percent", 6.5, "GENERAL_ONLY", "DIABETES_RANGE_LAB_VALUES"),
    ("patient.fasting_glucose_mg_dl", 126, "GENERAL_ONLY", "DIABETES_RANGE_LAB_VALUES"),
])
async def test_real_requests_follow_the_eligibility_rules(payload, path, value, status, reason):
    target = payload
    *parents, field = path.split(".")
    for parent in parents:
        target = target[parent]
    target[field] = value

    class NoCall(MockProvider):
        async def generate(self, context, schema):
            pytest.fail("Unexpected generation")

    body = (await post(real_app(NoCall()), payload)).json()

    assert body["status"] == status
    assert body["reason_codes"] == [reason]
    assert body["days"] == []


@pytest.mark.anyio
@pytest.mark.parametrize("plan_type", ["advice", "weekly"])
async def test_diabetes_range_labs_always_tell_the_user_to_see_a_doctor(payload, plan_type):
    payload["plan_type"] = plan_type
    payload["patient"]["hba1c_percent"] = 9

    body = (await post(real_app(), payload)).json()

    assert body["status"] == "GENERAL_ONLY"
    assert "Consultez un médecin" in body["message"]


@pytest.mark.anyio
async def test_labs_just_below_the_diabetes_range_keep_the_plan(payload):
    payload["patient"].update(hba1c_percent=6.4, fasting_glucose_mg_dl=125)

    assert (await post(real_app(), payload)).json()["status"] == "VALID"


@pytest.mark.anyio
async def test_unknown_allergies_still_block_a_real_plan(payload):
    payload["nutrition_profile"].update(allergy_status="UNKNOWN", allergies=[])

    response = await post(real_app(), payload)

    assert response.status_code == 422
    assert response.json()["error"]["details"][0]["rule"] == "ALLERGY_STATUS_UNKNOWN"


async def gemini_body(payload):
    """The exact HTTP body sent to Gemini, captured by a fake server."""
    sent = []

    def handler(request):
        sent.append(request)
        context = json.loads(json.loads(request.content)["contents"][0]["parts"][0]["text"])
        food = context["candidates"][0]
        draft = {"days": [
            {"day": day, "meals": [
                {"slot": slot, "ingredients": [
                    {"food_id": food["food_id"], "unit": food["units"][0], "quantity": 1}
                ]} for slot in context["slots"]
            ]} for day in range(1, context["day_count"] + 1)
        ]}
        return httpx.Response(200, json={"candidates": [{
            "finishReason": "STOP", "content": {"parts": [{"text": json.dumps(draft)}]},
        }]})

    app = create_app(
        settings(llm_provider="gemini", llm_model="gemini-test", llm_api_key="fake-key"),
        gemini_transport=httpx.MockTransport(handler), clock=lambda: NOW,
    )
    response = await post(app, payload)
    assert response.status_code == 200 and response.json()["status"] == "VALID"
    assert response.json()["metadata"]["provider"] == "gemini"
    assert len(sent) == 1
    return sent[0]


@pytest.mark.anyio
async def test_no_health_data_is_sent_to_gemini(payload):
    first = await gemini_body(payload)

    # Same foods allowed, but another person: every health value is different
    payload["request_id"] = "other-request"
    payload["patient"] = {
        "age": 71, "gender": "FEMALE", "height_cm": 158.5, "weight_kg": 97.3, "bmi": 38.73,
        "hba1c_percent": 6.1, "fasting_glucose_mg_dl": 119,
    }
    payload["assessment"].update(
        risk_label="MEDIUM", probability=0.5873, model_name="other_model", model_version="9.9.9",
        assessed_at="2026-12-05T10:11:12Z",
    )
    payload["nutrition_profile"].update(
        objectives=["WEIGHT_LOSS", "GLYCEMIC_SUPPORT"], allergies=["arachide"], budget_mad=77.7,
    )
    second = await gemini_body(payload)

    # Nothing about the person can be in the body if it stays identical, byte for byte
    assert first.content == second.content
    assert first.url == second.url
    assert dict(first.headers) == dict(second.headers)


@pytest.mark.anyio
async def test_gemini_receives_only_the_documented_fields(payload):
    payload["nutrition_profile"]["cuisine"] = "diabetic"
    request = await gemini_body(payload)
    context = json.loads(json.loads(request.content)["contents"][0]["parts"][0]["text"])

    assert set(context) == {"day_count", "slots", "candidates", "preferences"}
    assert context["preferences"] == {
        "cuisine": None, "budget_level": "MEDIUM", "cooking_time_minutes": 30,
    }
    for food in context["candidates"]:
        assert set(food) == {
            "food_id", "units", "name_fr", "category", "budget_band", "demo_max_quantity_by_unit",
        }
    text = request.content.decode().lower()
    for word in (
        "allerg", "peanut", "patient", "assessment", "risk", "probability", "screening", "hba1c",
        "glucose", "bmi", "weight", "age\\\"", "gender", "diabet", "pregnan", "kidney", "objective",
        "request_id", "remote",
    ):
        assert word not in text, word
