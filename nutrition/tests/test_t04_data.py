import json
from copy import deepcopy
from pathlib import Path

import pytest
from pydantic import ValidationError

from app.knowledge.datasets import FoodCatalog, StaticAdvice, load_food_catalog, load_static_advice
from app.schemas.request import RecommendationRequest

FIXTURE_DIRECTORY = Path(__file__).parent / "fixtures"
MANIFEST = json.loads((FIXTURE_DIRECTORY / "patients.json").read_text(encoding="utf-8"))
BASE_REQUEST = json.loads(
    (FIXTURE_DIRECTORY / MANIFEST["base_request"]).read_text(encoding="utf-8")
)
SCENARIOS = MANIFEST["scenarios"]


def apply_patch(target, patch):
    for field, value in patch.items():
        if isinstance(value, dict) and isinstance(target.get(field), dict):
            apply_patch(target[field], value)
        else:
            target[field] = deepcopy(value)


def make_payload(scenario):
    payload = deepcopy(BASE_REQUEST)
    apply_patch(payload, scenario["request_patch"])
    payload["request_id"] = f"{scenario['case_id']}-{scenario['variant']}"

    nonfinite_field = scenario["context"].get("nonfinite_field")
    if nonfinite_field:
        target = payload
        for key in nonfinite_field[:-1]:
            target = target[key]
        target[nonfinite_field[-1]] = float("nan")
    return payload


def test_fixture_catalogue_covers_each_numbered_scenario():
    case_ids = {scenario["case_id"] for scenario in SCENARIOS}
    variant_keys = {(scenario["case_id"], scenario["variant"]) for scenario in SCENARIOS}

    assert MANIFEST["fixture_version"] == "1.0"
    assert case_ids == {f"P{index:02d}" for index in range(1, 21)}
    assert len(variant_keys) == len(SCENARIOS)


@pytest.mark.parametrize(
    "scenario", SCENARIOS, ids=[f"{s['case_id']}-{s['variant']}" for s in SCENARIOS]
)
def test_scenario_matches_the_request_contract(scenario):
    payload = make_payload(scenario)
    rejected_field = scenario["expected"].get("schema_error_field")

    assert payload["data_mode"] == "synthetic"
    if rejected_field is None:
        request = RecommendationRequest.model_validate(payload)
        assert request.request_id == payload["request_id"]
        return

    with pytest.raises(ValidationError) as error:
        RecommendationRequest.model_validate(payload)

    assert tuple(rejected_field) in {detail["loc"] for detail in error.value.errors()}


def test_catalogue_links_to_scenarios():
    catalogue = {item.food_id: item for item in load_food_catalog().foods}
    scenarios = {(s["case_id"], s["variant"]): s for s in SCENARIOS}

    for scenario in SCENARIOS:
        for field in (
            "blocked_food_ids", "candidate_examples",
            "requires_verification_food_ids", "existing_plan_food_ids",
        ):
            assert set(scenario["context"].get(field, [])) <= catalogue.keys()

    vegetarian = scenarios["P04", "default"]["context"]
    assert all(not catalogue[food_id].vegetarian for food_id in vegetarian["blocked_food_ids"])
    peanut = scenarios["P05", "default"]["context"]
    affected_food = catalogue[peanut["blocked_food_ids"][0]]
    assert "PEANUT" in affected_food.allergens
    assert set(peanut["blocked_aliases"]) <= set(affected_food.synonyms)
    budget = scenarios["P06", "default"]["context"]
    assert all(
        catalogue[food_id].budget_band == "lower_cost_candidate"
        for food_id in budget["candidate_examples"]
    )
    halal = scenarios["P12", "default"]["context"]
    assert all(
        catalogue[food_id].halal_status == "requires_verification"
        for food_id in halal["requires_verification_food_ids"]
    )


def test_duplicate_food_id_is_rejected():
    data = load_food_catalog().model_dump()
    data["foods"].append(deepcopy(data["foods"][0]))

    with pytest.raises(ValidationError, match="Food identifiers must be unique"):
        FoodCatalog.model_validate(data)


def test_advice_references_existing_sources():
    knowledge = load_static_advice()
    source_ids = {source.source_id for source in knowledge.sources}

    assert knowledge.review_status == "awaiting_professional_review"
    assert {advice.source_id for advice in knowledge.advice} <= source_ids


def test_unknown_advice_source_is_rejected():
    knowledge = load_static_advice().model_dump()
    knowledge["advice"][0]["source_id"] = "UNKNOWN_SOURCE"

    with pytest.raises(ValidationError, match="Advice references an unknown source"):
        StaticAdvice.model_validate(knowledge)


@pytest.mark.parametrize("limits", [{}, {"ml": 30}, {"g": 0}, {"g": float("inf")}])
def test_catalogue_rejects_missing_or_invalid_portion_limits(limits):
    data = load_food_catalog().model_dump()
    data["foods"][0]["demo_max_quantity_by_unit"] = limits

    with pytest.raises(ValidationError):
        FoodCatalog.model_validate(data)
