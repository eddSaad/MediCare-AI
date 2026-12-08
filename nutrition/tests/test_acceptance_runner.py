import json
from contextlib import contextmanager

import httpx
from anyio.from_thread import start_blocking_portal

from app.config import Settings
from app.main import create_app
from tools.run_acceptance import ROUTE, run_gemini_suite, run_suite


@contextmanager
def local_client(app):
    with start_blocking_portal() as portal:
        with portal.wrap_async_context_manager(app.router.lifespan_context(app)):
            api = httpx.AsyncClient(transport=httpx.ASGITransport(app), base_url="http://test")
            def dispatch(request):
                result = portal.call(api.send, request)
                return httpx.Response(result.status_code, headers=result.headers, content=result.content)

            with portal.wrap_async_context_manager(api):
                with httpx.Client(transport=httpx.MockTransport(dispatch), base_url="http://test") as client:
                    yield client


def create_gemini_app(requests, *, fail_weekly=False):
    def provider(request):
        body = json.loads(request.content)
        context = json.loads(body["contents"][0]["parts"][0]["text"])
        requests.append(context)
        food = context["candidates"][0]
        quantity = 1
        if fail_weekly and context["day_count"] == 7:
            food = next(food for food in context["candidates"] if food["food_id"] == "F011")
            quantity = 250
        ingredient = {"food_id": food["food_id"], "unit": food["units"][0], "quantity": quantity}
        draft = {"days": [
            {
                "day": day,
                "meals": [
                    {"slot": slot, "ingredients": [ingredient]} for slot in context["slots"]
                ],
            }
            for day in range(1, context["day_count"] + 1)
        ]}
        return httpx.Response(200, json={"candidates": [{
            "finishReason": "STOP",
            "content": {"parts": [{"text": json.dumps(draft)}]},
        }]})

    settings = Settings(
        _env_file=None,
        app_env="development",
        llm_provider="gemini",
        llm_model="gemini-test",
        llm_api_key="fake-acceptance-key",
        synthetic_demo_enabled=True,
        synthetic_data_only=True,
    )
    return create_app(settings, gemini_transport=httpx.MockTransport(provider))


def test_runner_checks_four_cases_and_records_provenance_and_variety():
    requests = []
    with local_client(create_gemini_app(requests)) as client:
        report = run_gemini_suite(client, target="local", source_commit="1c6014f")

    assert report["passed"]
    assert report["source_commit"] == "1c6014f"
    checks = {check["name"]: check for check in report["checks"]}
    assert set(checks) == {"health", "daily", "weekly", "vegan-daily", "advice"}
    assert [context["day_count"] for context in requests] == [1, 7, 1]
    assert requests[2]["slots"] == ["breakfast", "lunch", "dinner", "snack"]
    for name in ("daily", "weekly", "vegan-daily"):
        assert checks[name]["provider"] == "gemini"
        assert checks[name]["model"] == "gemini-test"
        assert checks[name]["prompt_version"] == "synthetic-plan-v2"
        assert checks[name]["catalog_version"] == "1.1"
        assert checks[name]["elapsed_ms"] >= 0
    assert checks["weekly"]["unique_ingredient_ids"] == 1
    assert checks["weekly"]["repeated_ingredient_uses"] == 20
    assert checks["advice"]["provider"] == "static"
    assert checks["advice"]["outcome"] == "GENERAL_ONLY"
    assert "fake-acceptance-key" not in json.dumps(report)


def test_runner_rejects_mock_health_without_submitting_scenarios():
    def handler(request):
        assert request.url.path == "/health"
        return httpx.Response(200, json={"status": "ok", "mode": "mock"})

    with httpx.Client(transport=httpx.MockTransport(handler), base_url="http://test") as client:
        report = run_gemini_suite(client, target="local", source_commit=None)

    assert not report["passed"]
    assert report["checks"] == [{
        "name": "health", "passed": False, "http_status": 200,
        "reason": "Health check did not confirm Gemini mode",
    }]


def test_runner_records_sanitized_portion_failure_and_continues():
    requests = []
    with local_client(create_gemini_app(requests, fail_weekly=True)) as client:
        report = run_gemini_suite(client, target="local", source_commit=None)

    assert not report["passed"]
    checks = {check["name"]: check for check in report["checks"]}
    assert checks["weekly"]["http_status"] == 502
    assert checks["weekly"]["error_code"] == "nutrition_invalid_output"
    assert not checks["weekly"]["passed"]
    assert checks["vegan-daily"]["passed"]
    assert checks["advice"]["passed"]


def test_runner_independently_checks_portions_in_a_successful_response():
    with local_client(create_gemini_app([])) as api:
        def handler(request):
            if request.url.path == "/health":
                return httpx.Response(200, json=api.get("/health").json())
            assert request.url.path == ROUTE
            payload = json.loads(request.content)
            result = api.post(ROUTE, json=payload).json()
            if payload["request_id"] == "t10-daily":
                result["days"][0]["meals"][0]["ingredients"][0]["quantity"] = 10000
            return httpx.Response(200, json=result)

        with httpx.Client(transport=httpx.MockTransport(handler), base_url="http://test") as client:
            report = run_gemini_suite(client, target="local", source_commit=None)

    assert not report["passed"]
    daily = next(check for check in report["checks"] if check["name"] == "daily")
    assert daily["http_status"] == 200
    assert daily["reason"] == "Ingredient exceeds demo portion limit"


def test_mock_runner_keeps_full_regression_and_latency_checks():
    settings = Settings(
        _env_file=None, app_env="development", llm_provider="mock", synthetic_demo_enabled=True,
        synthetic_data_only=True,
    )
    with local_client(create_app(settings)) as client:
        report = run_suite(client, target="local", samples=1, source_commit=None)

    assert report["passed"], report["checks"]
    assert len(report["checks"]) == 13
    assert set(report["latency_ms"]) == {"daily", "weekly", "advice"}
