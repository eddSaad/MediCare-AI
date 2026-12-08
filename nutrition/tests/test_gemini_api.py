import json
from datetime import datetime, timezone
from pathlib import Path

import httpx
import pytest
from pydantic import ValidationError

from app.config import Settings
from app.main import create_app

ROUTE = "/api/v1/nutrition/recommend"
MODEL = "gemini-test"
TEST_KEY = "test-key-do-not-expose"


@pytest.fixture
def anyio_backend():
    return "asyncio"


@pytest.fixture
def payload():
    fixture = Path(__file__).parent / "fixtures" / "recommendation_request.json"
    return json.loads(fixture.read_text(encoding="utf-8"))


def gemini_settings(**overrides):
    return Settings(_env_file=None, **{
        "llm_provider": "gemini",
        "llm_model": MODEL,
        "llm_api_key": TEST_KEY,
        "synthetic_demo_enabled": True,
        "synthetic_data_only": True,
        **overrides,
    })


def application(settings, handler):
    return create_app(
        settings,
        gemini_transport=httpx.MockTransport(handler),
        clock=lambda: datetime(2026, 12, 8, tzinfo=timezone.utc),
    )


def provider_draft(request, *, use_unknown_food=False):
    body = json.loads(request.content)
    context = json.loads(body["contents"][0]["parts"][0]["text"])
    assert set(context) == {"candidates", "day_count", "slots"}
    food = context["candidates"][0]
    ingredient = {
        "food_id": "UNLISTED_FOOD" if use_unknown_food else food["food_id"],
        "unit": food["units"][0],
        "quantity": 1,
    }
    draft = {"days": [
        {"day": day, "meals": [
            {"slot": slot, "ingredients": [ingredient]} for slot in context["slots"]
        ]}
        for day in range(1, context["day_count"] + 1)
    ]}
    return httpx.Response(200, json={"candidates": [{
        "finishReason": "STOP",
        "content": {"parts": [{"text": json.dumps(draft)}]},
    }]})


@pytest.mark.parametrize("field,value", [
    ("synthetic_demo_enabled", False),
    ("synthetic_data_only", False),
    ("llm_model", " "),
    ("llm_api_key", ""),
])
def test_gemini_requires_safe_configuration(field, value):
    with pytest.raises(ValidationError) as error:
        gemini_settings(**{field: value})
    assert TEST_KEY not in str(error.value)


@pytest.mark.anyio
@pytest.mark.parametrize("plan_type,day_count", [("daily", 1), ("weekly", 7)])
async def test_plan_uses_configured_gemini_provider(payload, plan_type, day_count):
    sent = []

    def handler(request):
        sent.append(request)
        assert request.url.host == "generativelanguage.googleapis.com"
        assert request.url.path.endswith(f"/{MODEL}:generateContent")
        assert request.headers["x-goog-api-key"] == TEST_KEY
        assert TEST_KEY not in str(request.url)
        for field in ("patient", "assessment", "request_id", "nutrition_profile"):
            assert field not in request.content.decode()
        return provider_draft(request)

    app = application(gemini_settings(), handler)
    payload["plan_type"] = plan_type
    async with app.router.lifespan_context(app):
        async with httpx.AsyncClient(transport=httpx.ASGITransport(app), base_url="http://test") as client:
            health = await client.get("/health")
            result = await client.post(ROUTE, json=payload)
    assert app.state.recommendation_service is None
    assert health.json()["mode"] == "gemini"
    assert len(sent) == 1
    assert result.status_code == 200
    body = result.json()
    assert body["status"] == "VALID"
    assert len(body["days"]) == day_count
    assert body["metadata"]["provider"] == "gemini"
    assert body["metadata"]["model"] == MODEL
    assert body["metadata"]["prompt_version"] == "synthetic-plan-v1"
    assert TEST_KEY not in result.text


@pytest.mark.anyio
@pytest.mark.parametrize("case,code,outcome", [
    ("real", 422, "validation_error"),
    ("advice", 200, "GENERAL_ONLY"),
    ("referral", 200, "REFERRED"),
])
async def test_ineligible_or_static_scenarios_bypass_gemini(payload, case, code, outcome):
    def handler(_request):
        pytest.fail("Unexpected Gemini call")

    if case == "real":
        payload["data_mode"] = "real"
    elif case == "advice":
        payload["plan_type"] = "advice"
    else:
        payload["nutrition_profile"]["screening"]["diagnosed_diabetes"] = "yes"
    app = application(gemini_settings(), handler)
    async with app.router.lifespan_context(app):
        async with httpx.AsyncClient(transport=httpx.ASGITransport(app), base_url="http://test") as client:
            result = await client.post(ROUTE, json=payload)
    assert result.status_code == code
    if code == 422:
        assert result.json()["error"]["code"] == outcome
    else:
        assert result.json()["status"] == outcome
        assert result.json()["metadata"]["provider"] == "static"


@pytest.mark.anyio
@pytest.mark.parametrize("failure,status,code", [
    ("malformed", 502, "nutrition_invalid_output"),
    ("unknown_food", 502, "nutrition_invalid_output"),
    ("quota", 503, "nutrition_unavailable"),
    ("timeout", 504, "nutrition_timeout"),
])
async def test_gemini_failures_are_sanitized(payload, failure, status, code):
    def handler(request):
        if failure == "timeout":
            raise httpx.ReadTimeout(TEST_KEY, request=request)
        if failure == "quota":
            return httpx.Response(429, text=TEST_KEY)
        if failure == "unknown_food":
            return provider_draft(request, use_unknown_food=True)
        return httpx.Response(200, text=TEST_KEY)

    app = application(gemini_settings(), handler)
    async with app.router.lifespan_context(app):
        async with httpx.AsyncClient(transport=httpx.ASGITransport(app), base_url="http://test") as client:
            result = await client.post(ROUTE, json=payload)
    assert result.status_code == status
    assert result.json()["error"]["code"] == code
    assert TEST_KEY not in result.text
