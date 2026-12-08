import json

import httpx
import pytest

from app.providers.gemini import GeminiInvalidOutput, GeminiProvider, GeminiRequestError
from app.validators.plan import DraftPlan
from tools.run_gemini_demo import DEMO_FOOD_IDS, build_synthetic_demo, execute, run_probe

MODEL = "gemini-3.5-flash-lite"
TEST_KEY = "demo-test-only-key"


@pytest.fixture
def anyio_backend():
    return "asyncio"


def envelope(text, finish="STOP"):
    return {"candidates": [{"finishReason": finish, "content": {"parts": [{"text": text}]}}]}


def valid_draft(food_id="F001"):
    return {
        "days": [
            {
                "day": 1,
                "meals": [
                    {
                        "slot": slot,
                        "ingredients": [{"food_id": food_id, "quantity": 1, "unit": "g"}],
                    }
                    for slot in ("breakfast", "lunch", "dinner")
                ],
            }
        ]
    }


@pytest.mark.anyio
async def test_gemini_probe_sends_only_allowlisted_synthetic_context():
    def respond(request):
        assert request.method == "POST"
        assert request.url.host == "generativelanguage.googleapis.com"
        assert request.url.path == f"/v1beta/models/{MODEL}:generateContent"
        assert request.url.query == b""
        assert request.headers["x-goog-api-key"] == TEST_KEY
        assert TEST_KEY.encode() not in request.content

        body = json.loads(request.content)
        context = json.loads(body["contents"][0]["parts"][0]["text"])
        assert set(context) == {"day_count", "slots", "candidates", "preferences"}
        assert context["day_count"] == 1
        assert set(food["food_id"] for food in context["candidates"]) == DEMO_FOOD_IDS
        assert context["preferences"] is None
        for food in context["candidates"]:
            assert set(food) == {
                "food_id", "units", "name_fr", "category", "budget_band", "demo_max_quantity_by_unit",
            }
            assert set(food["demo_max_quantity_by_unit"]) == set(food["units"])

        config = body["generationConfig"]
        assert config["responseMimeType"] == "application/json"
        schema = config["responseJsonSchema"]
        assert schema["additionalProperties"] is False
        days = schema["properties"]["days"]
        assert days["minItems"] == days["maxItems"] == 1
        meals = days["items"]["properties"]["meals"]
        assert meals["minItems"] == meals["maxItems"] == 3
        assert "$ref" not in json.dumps(schema)

        return httpx.Response(200, json=envelope(json.dumps(valid_draft())))

    async with httpx.AsyncClient(transport=httpx.MockTransport(respond)) as client:
        provider = GeminiProvider(model=MODEL, api_key=TEST_KEY, client=client)

        assert await run_probe(provider) == (1, 3)


@pytest.mark.anyio
@pytest.mark.parametrize(
    ("finish", "text"),
    [
        ("MAX_TOKENS", '{"days": []}'),
        ("SAFETY", '{"days": []}'),
        ("STOP", "Here is your result"),
        ("STOP", '[]'),
        ("STOP", '{"days": [], "days": []}'),
        ("STOP", '{"days": NaN}'),
    ],
)
async def test_provider_rejects_unusable_or_non_strict_json(finish, text):
    transport = httpx.MockTransport(lambda _: httpx.Response(200, json=envelope(text, finish)))
    context, _ = build_synthetic_demo()

    async with httpx.AsyncClient(transport=transport) as client:
        provider = GeminiProvider(model=MODEL, api_key=TEST_KEY, client=client)
        with pytest.raises(GeminiInvalidOutput):
            await provider.generate(context, DraftPlan.model_json_schema())


@pytest.mark.anyio
async def test_valid_json_with_disallowed_food_is_rejected_by_shared_validator():
    transport = httpx.MockTransport(
        lambda _: httpx.Response(200, json=envelope(json.dumps(valid_draft("F016"))))
    )

    async with httpx.AsyncClient(transport=transport) as client:
        provider = GeminiProvider(model=MODEL, api_key=TEST_KEY, client=client)
        with pytest.raises(ValueError, match="outside the eligible candidate set"):
            await run_probe(provider)


@pytest.mark.anyio
@pytest.mark.parametrize(("status", "reason"), [(400, "request_rejected"), (403, "authentication"),
                                                 (404, "model_unavailable"), (429, "quota"), (503, "upstream")])
async def test_http_errors_are_mapped_without_exposing_body(status, reason):
    transport = httpx.MockTransport(
        lambda _: httpx.Response(status, json={"error": {"message": "private upstream detail"}})
    )

    async with httpx.AsyncClient(transport=transport) as client:
        provider = GeminiProvider(model=MODEL, api_key=TEST_KEY, client=client)
        with pytest.raises(GeminiRequestError) as exc_info:
            await run_probe(provider)

    assert exc_info.value.reason == reason
    assert exc_info.value.status == status
    assert "private upstream detail" not in str(exc_info.value)


@pytest.mark.anyio
async def test_timeout_is_reported_without_request_details():
    def timeout(request):
        raise httpx.ReadTimeout("private upstream detail", request=request)

    async with httpx.AsyncClient(transport=httpx.MockTransport(timeout)) as client:
        provider = GeminiProvider(model=MODEL, api_key=TEST_KEY, client=client)
        with pytest.raises(TimeoutError, match="Gemini request timed out"):
            await run_probe(provider)


@pytest.mark.anyio
async def test_offline_demo_opens_no_http_client(monkeypatch, capsys):
    def forbid_network(*args, **kwargs):
        pytest.fail("Offline demo attempted to create an HTTP client")

    monkeypatch.setattr(httpx, "AsyncClient", forbid_network)

    assert await execute(live=False, model=None) == 0
    assert "VALID provider=mock model=fixture-v1 days=1 meals=3 mode=offline" in capsys.readouterr().out
