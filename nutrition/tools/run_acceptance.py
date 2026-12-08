import argparse
import json
import math
import statistics
import time
from copy import deepcopy
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Literal

import httpx
from pydantic import TypeAdapter, ValidationError

from app.knowledge.datasets import load_food_catalog
from app.schemas.response import ErrorResponse, RecommendationResponse, ValidPlanResponse

FIXTURE = Path(__file__).resolve().parents[1] / "tests/fixtures/recommendation_request.json"
ROUTE = "/api/v1/nutrition/recommend"
RESPONSE = TypeAdapter(RecommendationResponse)
PLAN_TARGET_MS = {"advice": 30_000, "daily": 30_000, "weekly": 90_000}


class AcceptanceFailure(Exception):
    pass


@dataclass(frozen=True)
class Scenario:
    name: str
    payload: dict
    expected_http: int
    expected_status: str
    days: int = 0
    reason: str | None = None
    source_ids: tuple[str, ...] | None = None


def require(condition: bool, diagnostic: str) -> None:
    if not condition:
        raise AcceptanceFailure(diagnostic)


def make_scenarios() -> list[Scenario]:
    def sample(name, plan_type="weekly"):
        payload = json.loads(FIXTURE.read_text(encoding="utf-8"))
        payload["request_id"] = f"t10-{name}"
        payload["plan_type"] = plan_type
        payload["assessment"]["assessed_at"] = datetime.now(timezone.utc).isoformat()
        return payload

    daily = sample("daily", "daily")
    weekly = sample("weekly")

    advice = sample("advice", "advice")
    advice["nutrition_profile"].update(objectives=[], budget_level="UNSPECIFIED")

    high = sample("high")
    high["assessment"]["risk_label"] = "HIGH"

    referral = sample("referral")
    referral["nutrition_profile"]["screening"]["diagnosed_diabetes"] = "yes"

    symptoms = sample("symptoms", "advice")
    symptoms["nutrition_profile"]["screening"]["concerning_symptoms"] = "yes"

    missing = sample("missing-assessment")
    missing["assessment"] = None

    preview = sample("preview")
    preview["assessment"].update(source="static", preview=True, risk_label="HIGH")

    invalid = sample("invalid")
    invalid["patient"]["height_cm"] = 99

    unknown = sample("allergy-unknown")
    unknown["nutrition_profile"].update(allergy_status="UNKNOWN", allergies=[])

    real = sample("real-mode")
    real["data_mode"] = "real"

    return [
        Scenario("daily", daily, 200, "VALID", days=1),
        Scenario("weekly", weekly, 200, "VALID", days=7),
        Scenario("advice", advice, 200, "GENERAL_ONLY", source_ids=("FDA_FOOD_ALLERGIES",)),
        Scenario("high-risk", high, 200, "GENERAL_ONLY"),
        Scenario("referral", referral, 200, "REFERRED", reason="DIAGNOSED_DIABETES"),
        Scenario("symptoms", symptoms, 200, "REFERRED", reason="CONCERNING_SYMPTOMS"),
        Scenario("missing-assessment", missing, 200, "GENERAL_ONLY"),
        Scenario("static-preview", preview, 200, "GENERAL_ONLY"),
        Scenario("invalid-height", invalid, 422, "validation_error", reason="invalid_value"),
        Scenario("unknown-allergy", unknown, 422, "validation_error", reason="ALLERGY_STATUS_UNKNOWN"),
        Scenario("real-mode", real, 422, "validation_error", reason="synthetic_only"),
    ]


def make_gemini_scenarios() -> list[Scenario]:
    scenarios = {scenario.name: scenario for scenario in make_scenarios()}
    vegan = deepcopy(scenarios["daily"].payload)
    vegan["request_id"] = "gemini-vegan-daily"
    vegan["nutrition_profile"].update(dietary_restrictions=["HALAL", "VEGAN"], meals_per_day=4)
    return [
        scenarios["daily"],
        scenarios["weekly"],
        Scenario("vegan-daily", vegan, 200, "VALID", days=1),
        scenarios["advice"],
    ]


def verify_plan(
    result: ValidPlanResponse, scenario: Scenario, catalogue: dict, *, provider: str = "mock"
) -> dict:
    require(result.metadata.provider == provider, "Unexpected plan provider")
    require(len(result.days) == scenario.days, "Unexpected day count")
    allergens = set(scenario.payload["nutrition_profile"]["allergies"])
    restrictions = set(scenario.payload["nutrition_profile"]["dietary_restrictions"])
    expected_meals = scenario.payload["nutrition_profile"]["meals_per_day"]
    unique_ingredients = set()
    ingredient_uses = 0
    complete_meals = 0
    incomplete_meals = 0

    for day in result.days:
        require(len(day.meals) == expected_meals, "Unexpected meal count")
        for meal in day.meals:
            meal_ingredients = {ingredient.food_id for ingredient in meal.ingredients}
            require(len(meal_ingredients) == len(meal.ingredients), "Duplicate ingredient within a meal")
            for ingredient in meal.ingredients:
                food = catalogue.get(ingredient.food_id)
                require(food is not None, "Ingredient outside the catalogue")
                require(not allergens.intersection(food.allergens), "Fixture allergen in a plan")
                require(ingredient.unit in food.units, "Ingredient unit outside the catalogue")
                require(ingredient.label == food.name_fr, "Ingredient label differs from the catalogue")
                if "HALAL" in restrictions:
                    require(food.halal_status == "candidate", "Ingredient requires halal verification")
                if "VEGAN" in restrictions:
                    require(food.vegan, "Non-vegan ingredient in a vegan plan")
                maximum = food.demo_max_quantity_by_unit.get(ingredient.unit)
                if maximum is not None:
                    require(0 < ingredient.quantity <= maximum, "Ingredient exceeds demo portion limit")
                unique_ingredients.add(food.food_id)
                ingredient_uses += 1

            estimate = meal.nutrients
            require(estimate is not None, "No nutrient coverage returned")
            if estimate.status == "complete":
                require(estimate.totals is not None, "Complete estimate is missing totals")
                complete_meals += 1
            else:
                require(estimate.totals is None, "Incomplete estimate returned totals")
                incomplete_meals += 1

    if provider == "mock" and scenario.days == 7:
        require(complete_meals > 0 and incomplete_meals > 0, "Weekly coverage paths not exercised")
    evidence = {
        "unique_ingredient_ids": len(unique_ingredients),
        "complete_meals": complete_meals,
        "incomplete_meals": incomplete_meals,
    }
    if provider == "gemini":
        evidence["repeated_ingredient_uses"] = ingredient_uses - len(unique_ingredients)
    return evidence


def verify_response(
    response: httpx.Response, scenario: Scenario, catalogue: dict, *, provider: str = "mock"
) -> dict:
    require(response.status_code == scenario.expected_http, f"Unexpected HTTP status {response.status_code}")
    if response.status_code == 422:
        try:
            error = ErrorResponse.model_validate_json(response.content).error
        except ValidationError:
            raise AcceptanceFailure("Error response does not match the contract") from None
        require(error.code == scenario.expected_status, "Unexpected error code")
        rules = {item.rule for item in error.details or []}
        require(scenario.reason in rules, "Expected validation rule is missing")
        return {}

    try:
        result = RESPONSE.validate_json(response.content)
    except ValidationError:
        raise AcceptanceFailure("Success response does not match the contract") from None

    require(result.request_id == scenario.payload["request_id"], "Request ID does not match")
    require(result.plan_type == scenario.payload["plan_type"], "Plan type does not match")
    require(result.status == scenario.expected_status, "Unexpected result status")
    if isinstance(result, ValidPlanResponse):
        evidence = verify_plan(result, scenario, catalogue, provider=provider)
    else:
        require(result.metadata.provider == "static", "Unexpected advice or referral provider")
        require(result.days == [], "Advice or referral contains a plan")
        if scenario.source_ids is not None:
            require(tuple(result.source_ids) == scenario.source_ids, "Unexpected advice sources")
        if scenario.reason is not None:
            require(scenario.reason in getattr(result, "reason_codes", []), "Expected referral reason is missing")
        evidence = {}

    if provider == "gemini":
        metadata = result.metadata
        if isinstance(result, ValidPlanResponse):
            require(metadata.prompt_version != "not_used", "Gemini prompt provenance is missing")
        else:
            require(metadata.prompt_version == "not_used", "Static fallback claims a prompt")
        evidence.update(
            provider=metadata.provider,
            model=metadata.model,
            engine_version=metadata.engine_version,
            prompt_version=metadata.prompt_version,
            catalog_version=metadata.catalog_version,
        )
    return evidence


def run_suite(
    client: httpx.Client, *, target: Literal["local", "docker"], samples: int, source_commit: str | None
) -> dict:
    report = {
        "target": target,
        "source_commit": source_commit,
        "run_at_utc": datetime.now(timezone.utc).isoformat(),
        "checks": [],
        "latency_ms": {},
        "passed": False,
    }
    catalogue = {food.food_id: food for food in load_food_catalog().foods}
    active_check = "health"

    try:
        health = client.get("/health")
        require(health.status_code == 200, f"Unexpected health HTTP status {health.status_code}")
        require(health.json() == {"status": "ok", "version": "0.1.0", "mode": "mock"}, "Unexpected health body")
        report["checks"].append({"name": active_check, "passed": True})

        active_check = "openapi"
        expected_docs_status = 404 if target == "docker" else 200
        docs = client.get("/openapi.json")
        require(docs.status_code == expected_docs_status, f"Unexpected OpenAPI HTTP status {docs.status_code}")
        report["checks"].append({"name": active_check, "passed": True, "http_status": docs.status_code})

        scenarios = make_scenarios()
        for scenario in scenarios:
            active_check = scenario.name
            response = client.post(ROUTE, json=scenario.payload)
            evidence = verify_response(response, scenario, catalogue)
            report["checks"].append({
                "name": scenario.name,
                "passed": True,
                "http_status": response.status_code,
                "outcome": scenario.expected_status,
                **evidence,
            })

        for scenario in scenarios[:3]:
            active_check = f"{scenario.name}-latency"
            timings = []
            for index in range(1, samples + 1):
                payload = {**scenario.payload, "request_id": f"t10-{scenario.name}-sample-{index}"}
                started = time.perf_counter()
                response = client.post(ROUTE, json=payload)
                timings.append((time.perf_counter() - started) * 1000)
                sampled = Scenario(
                    scenario.name, payload, scenario.expected_http, scenario.expected_status,
                    days=scenario.days, source_ids=scenario.source_ids,
                )
                verify_response(response, sampled, catalogue)
            p95 = sorted(timings)[math.ceil(0.95 * len(timings)) - 1]
            target_ms = PLAN_TARGET_MS[scenario.name]
            report["latency_ms"][scenario.name] = {
                "samples": samples,
                "p50": round(statistics.median(timings), 2),
                "p95": round(p95, 2),
                "project_target_p95": target_ms,
                "within_project_target": p95 <= target_ms,
            }

        report["passed"] = True
    except AcceptanceFailure as error:
        report["checks"].append({"name": active_check, "passed": False, "reason": str(error)})
    except (httpx.RequestError, json.JSONDecodeError):
        report["checks"].append({
            "name": active_check, "passed": False, "reason": "Local HTTP connection or JSON error."
        })

    return report


def run_gemini_suite(
    client: httpx.Client, *, target: Literal["local", "docker"], source_commit: str | None
) -> dict:
    report = {
        "target": target,
        "provider": "gemini",
        "source_commit": source_commit,
        "run_at_utc": datetime.now(timezone.utc).isoformat(),
        "checks": [],
        "passed": False,
    }
    catalogue = load_food_catalog()
    foods = {food.food_id: food for food in catalogue.foods}
    checks = report["checks"]

    health_check = {"name": "health", "passed": False}
    checks.append(health_check)
    try:
        health = client.get("/health")
        health_check["http_status"] = health.status_code
        require(health.status_code == 200, "Unexpected health HTTP status")
        body = health.json()
        require(
            isinstance(body, dict) and body.get("mode") == "gemini" and body.get("status") == "ok",
            "Health check did not confirm Gemini mode",
        )
        health_check["passed"] = True
    except AcceptanceFailure as error:
        health_check["reason"] = str(error)
        return report
    except (httpx.RequestError, ValueError):
        health_check["reason"] = "Local HTTP connection or JSON error."
        return report

    for scenario in make_gemini_scenarios():
        check = {"name": scenario.name, "passed": False}
        checks.append(check)
        started = time.perf_counter()
        try:
            response = client.post(ROUTE, json=scenario.payload)
        except httpx.RequestError:
            check["elapsed_ms"] = round((time.perf_counter() - started) * 1000, 2)
            check["reason"] = "Local HTTP request failed."
            continue
        check["elapsed_ms"] = round((time.perf_counter() - started) * 1000, 2)
        check["http_status"] = response.status_code
        if response.status_code != scenario.expected_http:
            try:
                check["error_code"] = ErrorResponse.model_validate_json(response.content).error.code
            except ValidationError:
                pass
        try:
            evidence = verify_response(response, scenario, foods, provider="gemini")
            require(evidence["catalog_version"] == catalogue.catalog_version, "Catalogue version differs")
            check.update(passed=True, outcome=scenario.expected_status, **evidence)
        except AcceptanceFailure as error:
            check["reason"] = str(error)

    report["passed"] = all(check["passed"] for check in checks)
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description="Run standalone nutrition acceptance checks on localhost.")
    parser.add_argument("--target", choices=("local", "docker"), default="local")
    parser.add_argument("--port", type=int, default=8001)
    parser.add_argument("--provider", choices=("mock", "gemini"), default="mock")
    parser.add_argument("--samples", type=int, help="Mock latency samples per case (default: 10)")
    parser.add_argument("--source-commit", help="Commit SHA of the service source under test")
    args = parser.parse_args()
    if not 1 <= args.port <= 65535:
        parser.error("Use port 1–65535")
    if args.samples is not None and (args.provider == "gemini" or not 1 <= args.samples <= 100):
        parser.error("--samples is only available for mock runs and must be between 1 and 100")

    with httpx.Client(
        base_url=f"http://127.0.0.1:{args.port}", timeout=100, trust_env=False
    ) as client:
        if args.provider == "gemini":
            report = run_gemini_suite(client, target=args.target, source_commit=args.source_commit)
        else:
            report = run_suite(
                client, target=args.target, samples=args.samples or 10, source_commit=args.source_commit
            )

    print(json.dumps(report, indent=2, ensure_ascii=True))
    return 0 if report["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
