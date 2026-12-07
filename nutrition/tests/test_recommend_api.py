import json
from pathlib import Path

import pytest
from httpx import ASGITransport, AsyncClient

from app.config import Settings
from app.main import create_app

ROUTE = "/api/v1/nutrition/recommend"
FIXTURE = Path(__file__).parent / "fixtures" / "recommendation_request.json"


@pytest.fixture
def anyio_backend():
    return "asyncio"


@pytest.fixture
async def client():
    settings = Settings(
        _env_file=None, app_env="development", llm_provider="mock", synthetic_demo_enabled=False
    )
    transport = ASGITransport(app=create_app(settings))
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        yield client


@pytest.fixture
def payload():
    return json.loads(FIXTURE.read_text(encoding="utf-8"))


@pytest.mark.anyio
@pytest.mark.parametrize("data_mode", ["synthetic", "real"])
async def test_valid_payload_reports_engine_unavailable(client, payload, data_mode):
    payload["data_mode"] = data_mode
    response = await client.post(ROUTE, json=payload)

    assert response.status_code == 503
    assert response.json() == {
        "error": {
            "code": "nutrition_unavailable",
            "message": "Le moteur de recommandation est indisponible.",
        }
    }


@pytest.mark.anyio
async def test_missing_field_returns_structured_validation_error(client, payload):
    del payload["assessment"]["preview"]
    response = await client.post(ROUTE, json=payload)

    assert response.status_code == 422
    assert response.json() == {
        "error": {
            "code": "validation_error",
            "message": "Requête invalide.",
            "details": [
                {
                    "field": "assessment.preview",
                    "rule": "required",
                    "message": "Ce champ est obligatoire.",
                }
            ],
        }
    }


@pytest.mark.anyio
async def test_validation_errors_omit_submitted_values_and_unknown_key_names(client, payload):
    payload["patient"]["unexpected-private-key"] = "unexpected-private-value"
    payload["patient"]["age"] = "unexpected-private-age"
    response = await client.post(ROUTE, json=payload)

    assert response.status_code == 422
    details = response.json()["error"]["details"]
    assert {(detail["field"], detail["rule"]) for detail in details} == {
        ("patient", "unexpected_field"),
        ("patient.age", "invalid_value"),
    }
    assert "unexpected-private" not in response.text


@pytest.mark.anyio
async def test_malformed_json_returns_sanitized_body_error(client):
    response = await client.post(
        ROUTE,
        content='{"sensitive-key": "unfinished',
        headers={"Content-Type": "application/json"},
    )

    assert response.status_code == 422
    assert response.json()["error"]["details"] == [
        {
            "field": "body",
            "rule": "invalid_json",
            "message": "Le corps de la requête doit être un JSON valide.",
        }
    ]
    assert "sensitive-key" not in response.text


@pytest.mark.anyio
async def test_openapi_publishes_request_and_response_contracts(client):
    response = await client.get("/openapi.json")

    assert response.status_code == 200
    operation = response.json()["paths"][ROUTE]["post"]
    request_schema = operation["requestBody"]["content"]["application/json"]["schema"]
    assert request_schema["$ref"].endswith("/RecommendationRequest")

    responses = operation["responses"]
    success = responses["200"]["content"]["application/json"]["schema"]
    assert success["discriminator"]["propertyName"] == "status"
    assert set(success["discriminator"]["mapping"]) == {"VALID", "GENERAL_ONLY", "REFERRED"}
    for status in ("422", "502", "503", "504"):
        error_schema = responses[status]["content"]["application/json"]["schema"]
        assert error_schema["$ref"].endswith("/ErrorResponse")
