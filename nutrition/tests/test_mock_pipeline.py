import asyncio
import json
from dataclasses import asdict
from datetime import datetime, timezone
from pathlib import Path

import pytest
from httpx import ASGITransport, AsyncClient

from app.config import Settings
from app.knowledge.datasets import load_food_catalog, load_static_advice
from app.main import create_app
from app.providers.base import ProviderUnavailable
from app.providers.mock import MockProvider

NOW = datetime(2026, 12, 8, tzinfo=timezone.utc)
ROUTE = "/api/v1/nutrition/recommend"
FIXTURE = Path(__file__).parent / "fixtures" / "recommendation_request.json"


class TrackingProvider(MockProvider):
    def __init__(self, failure=None):
        self.calls = []
        self.failure = failure

    async def generate(self, context, schema):
        self.calls.append(context)
        if self.failure == "timeout":
            await asyncio.sleep(10)
        if self.failure == "quota":
            raise ProviderUnavailable("Internal provider text must stay private")

        draft = await super().generate(context, schema)
        if self.failure == "partial":
            draft["days"].pop()
            return draft

        first_meal = draft["days"][0]["meals"][0]
        ingredient = first_meal["ingredients"][0]
        if self.failure == "excluded":
            ingredient["food_id"] = "F016"
        elif self.failure == "unknown":
            ingredient["food_id"] = "UNKNOWN"
        elif self.failure == "unit":
            ingredient["unit"] = "ml"
        elif self.failure == "quantity":
            ingredient["quantity"] = -1
        elif self.failure == "duplicate":
            first_meal["ingredients"][1] = ingredient.copy()
        elif self.failure == "slot":
            first_meal["slot"] = "lunch"
        elif self.failure == "meal_count":
            draft["days"][0]["meals"].pop()
        elif self.failure == "free_text":
            first_meal["preparation"] = "Untrusted instructions"
        return draft


@pytest.fixture
def anyio_backend():
    return "asyncio"


@pytest.fixture
def payload():
    return json.loads(FIXTURE.read_text(encoding="utf-8"))


def demo_app(provider, *, timeout=1.0, synthetic_only=True):
    settings = Settings(
        _env_file=None, app_env="test", llm_provider="mock",
        synthetic_demo_enabled=True, synthetic_data_only=synthetic_only,
        demo_assessment_max_age_days=7, llm_timeout_seconds=timeout,
    )
    return create_app(settings, provider=provider, clock=lambda: NOW)


async def post(app, payload):
    async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as client:
        return await client.post(ROUTE, json=payload)


@pytest.mark.anyio
@pytest.mark.parametrize(("plan_type", "meal_count", "day_count"), [("weekly", 3, 7), ("daily", 4, 1)])
async def test_mock_returns_complete_deterministic_plan(payload, plan_type, meal_count, day_count):
    provider = TrackingProvider()
    app = demo_app(provider)
    payload["plan_type"] = plan_type
    payload["nutrition_profile"]["meals_per_day"] = meal_count

    response = await post(app, payload)
    repeat = await post(app, payload)

    assert response.status_code == repeat.status_code == 200
    body = response.json()
    assert body == repeat.json()
    assert body["status"] == "VALID"
    assert body["plan_type"] == plan_type
    assert body["request_id"] == payload["request_id"]
    assert body["metadata"]["provider"] == "mock"
    assert body["source_ids"] == []
    days = body["days"]
    assert [day["day"] for day in days] == list(range(1, day_count + 1))
    assert all(len(day["meals"]) == meal_count for day in days)
    assert len(provider.calls) == 2
    assert set(asdict(provider.calls[0])) == {"day_count", "slots", "candidates", "preferences"}
    catalogue = {food.food_id: food for food in load_food_catalog().foods}
    for day in days:
        for meal in day["meals"]:
            assert meal["nutrients"]["total_ingredients"] == len(meal["ingredients"])
            for ingredient in meal["ingredients"]:
                food = catalogue[ingredient["food_id"]]
                assert food.food_id != "F016"
                assert food.halal_status == "candidate"
                assert ingredient["label"] == food.name_fr
                assert ingredient["unit"] in food.units
                assert ingredient["quantity"] <= food.demo_max_quantity_by_unit[ingredient["unit"]]


@pytest.mark.anyio
async def test_advice_uses_static_sources_without_a_provider_call(payload):
    provider = TrackingProvider()
    payload.update(plan_type="advice", assessment=None, patient=None, nutrition_profile=None)

    response = await post(demo_app(provider), payload)

    assert response.status_code == 200
    assert response.json()["status"] == "GENERAL_ONLY"
    assert response.json()["metadata"]["provider"] == "static"
    assert response.json()["days"] == []
    assert set(response.json()["source_ids"]) == {card.source_id for card in load_static_advice().advice}
    assert provider.calls == []


@pytest.mark.anyio
async def test_missing_assessment_uses_static_fallback_without_a_provider_call(payload):
    provider = TrackingProvider()
    payload["assessment"] = None

    response = await post(demo_app(provider), payload)

    assert response.status_code == 200
    assert response.json()["status"] == "GENERAL_ONLY"
    assert response.json()["days"] == []
    assert provider.calls == []


@pytest.mark.anyio
async def test_referral_takes_priority_over_generation(payload):
    provider = TrackingProvider()
    payload["nutrition_profile"]["screening"]["concerning_symptoms"] = "yes"

    response = await post(demo_app(provider), payload)

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "REFERRED"
    assert body["days"] == []
    assert body["reason_codes"] == ["CONCERNING_SYMPTOMS"]
    assert provider.calls == []


@pytest.mark.anyio
@pytest.mark.parametrize(
    ("profile_patch", "rule"),
    [
        ({"allergy_status": "UNKNOWN", "allergies": []}, "ALLERGY_STATUS_UNKNOWN"),
        ({"allergies": ["UNRECOGNIZED"]}, "UNSUPPORTED_ALLERGY"),
        ({"dietary_restrictions": ["CARNIVORE"]}, "UNSUPPORTED_DIETARY_RESTRICTION"),
    ],
)
async def test_incomplete_or_unsupported_constraints_stop_before_provider(payload, profile_patch, rule):
    provider = TrackingProvider()
    payload["nutrition_profile"].update(profile_patch)

    response = await post(demo_app(provider), payload)

    assert response.status_code == 422
    assert response.json()["error"]["details"][0]["rule"] == rule
    assert provider.calls == []


@pytest.mark.anyio
async def test_real_data_mode_is_rejected_without_a_provider_call(payload):
    provider = TrackingProvider()
    payload["data_mode"] = "real"

    response = await post(demo_app(provider), payload)

    assert response.status_code == 422
    assert response.json()["error"]["details"][0]["rule"] == "synthetic_only"
    assert provider.calls == []


@pytest.mark.anyio
async def test_disabling_synthetic_guard_does_not_enable_the_demo(payload):
    provider = TrackingProvider()

    response = await post(demo_app(provider, synthetic_only=False), payload)

    assert response.status_code == 503
    assert provider.calls == []


@pytest.mark.anyio
@pytest.mark.parametrize(
    "failure",
    ["partial", "excluded", "unknown", "unit", "quantity", "duplicate", "slot", "meal_count", "free_text"],
)
async def test_invalid_provider_output_is_rejected_without_releasing_a_plan(payload, failure):
    provider = TrackingProvider(failure)
    if failure == "meal_count":
        payload["nutrition_profile"]["meals_per_day"] = 4

    response = await post(demo_app(provider), payload)

    assert response.status_code == 502
    assert response.json()["error"]["code"] == "nutrition_invalid_output"
    assert "days" not in response.json()
    assert "Untrusted instructions" not in response.text
    assert len(provider.calls) == 1


@pytest.mark.anyio
@pytest.mark.parametrize(
    ("failure", "status", "code"),
    [("timeout", 504, "nutrition_timeout"), ("quota", 503, "nutrition_unavailable")],
)
async def test_provider_failures_are_bounded_and_sanitized(payload, failure, status, code):
    provider = TrackingProvider(failure)

    response = await post(demo_app(provider, timeout=0.05), payload)

    assert response.status_code == status
    assert response.json()["error"]["code"] == code
    assert "Internal provider text" not in response.text
    assert len(provider.calls) == 1
