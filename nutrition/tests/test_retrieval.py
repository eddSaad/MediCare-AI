import json
from datetime import datetime, timezone
from pathlib import Path

import pytest
from httpx import ASGITransport, AsyncClient
from pydantic import ValidationError

from app.config import Settings
from app.knowledge.datasets import load_static_advice
from app.knowledge.retrieval_corpus import RetrievalCorpus, load_retrieval_corpus
from app.main import create_app
from app.providers.mock import MockProvider
from app.schemas.request import NutritionProfile
from app.services.retrieval import AdviceRetriever, select_general_advice

FIXTURE = Path(__file__).parent / "fixtures" / "recommendation_request.json"
NOW = datetime(2026, 12, 8, tzinfo=timezone.utc)
ROUTE = "/api/v1/nutrition/recommend"


@pytest.fixture
def retriever():
    return AdviceRetriever(load_retrieval_corpus())


@pytest.fixture
def anyio_backend():
    return "asyncio"


@pytest.mark.parametrize(
    ("query", "card_id", "source_id"),
    [
        ("prévention diversité légumineuses", "PREVENTION_VARIETY", "WHO_HEALTHY_DIET"),
        ("VEGETARIEN protéines végétales", "VEGETARIAN_DIVERSITY", "WHO_HEALTHY_DIET"),
        ("budget prix disponible abordable", "BUDGET_LOCAL", "WHO_FAO_HEALTHY_DIETS"),
        ("allergie étiquette contact croisé", "ALLERGY_LABELS", "FDA_FOOD_ALLERGIES"),
    ],
)
def test_reference_queries_rank_the_expected_card_first(retriever, query, card_id, source_id):
    hits = retriever.search(query, clear_screening=True, no_declared_allergies=True, top_k=1)

    assert len(hits) == 1
    assert hits[0].card.card_id == card_id
    assert hits[0].card.source_id == source_id
    assert 0.15 <= hits[0].score <= 1


def test_unapproved_profile_fields_do_not_enter_the_query(retriever):
    profile = NutritionProfile(
        objectives=["GLYCEMIC_SUPPORT"],
        allergy_status="NONE",
        disliked_foods=["FDA_FOOD_ALLERGIES"],
        cuisine="vegetarien",
    )

    result = select_general_advice(profile, retriever, load_static_advice())

    assert result.model == "rules-v1"
    assert result.knowledge_version == "1.0"
    assert set(result.source_ids) == {"WHO_HEALTHY_DIET", "WHO_FAO_HEALTHY_DIETS"}


@pytest.mark.parametrize(
    ("clear_screening", "no_declared_allergies"),
    [(False, True), (True, False), (False, False)],
)
def test_food_specific_cards_are_filtered_before_ranking(
    retriever, clear_screening, no_declared_allergies
):
    hits = retriever.search(
        "végétarien protéines végétales",
        topics={"vegetarian"},
        clear_screening=clear_screening,
        no_declared_allergies=no_declared_allergies,
    )

    assert hits == []


def test_no_matching_terms_falls_below_threshold(retriever):
    assert retriever.search("astronomie télescope") == []
    assert retriever.search("et de la") == []


def test_incomplete_screening_uses_neutral_fallback_for_vegetarian_query(retriever):
    profile = NutritionProfile(allergy_status="NONE", dietary_restrictions=["VEGETARIAN"])

    result = select_general_advice(profile, retriever, load_static_advice())

    assert result.model == "rules-v1"
    assert len(result.texts) == 2
    assert "légumineuses" not in " ".join(result.texts)


def test_corpus_rejects_a_card_with_no_known_source():
    corpus = load_retrieval_corpus().model_dump()
    corpus["cards"][0]["source_id"] = "UNKNOWN_SOURCE"

    with pytest.raises(ValidationError, match="Corpus card references an unknown source"):
        RetrievalCorpus.model_validate(corpus)


class ProviderMustNotRun(MockProvider):
    async def generate(self, context, schema):
        pytest.fail("The advice or referral path attempted a provider call")


def demo_app():
    settings = Settings(
        _env_file=None,
        app_env="test",
        llm_provider="mock",
        synthetic_demo_enabled=True,
        synthetic_data_only=True,
    )
    return create_app(settings, provider=ProviderMustNotRun(), clock=lambda: NOW)


async def post(payload):
    transport = ASGITransport(app=demo_app())
    async with AsyncClient(transport=transport, base_url="http://test") as client:
        return await client.post(ROUTE, json=payload)


@pytest.fixture
def synthetic_advice():
    payload = json.loads(FIXTURE.read_text(encoding="utf-8"))
    payload["plan_type"] = "advice"
    return payload


@pytest.mark.anyio
async def test_http_advice_cites_only_the_cards_it_returns(synthetic_advice):
    synthetic_advice["nutrition_profile"].update(
        {"objectives": [], "allergy_status": "DECLARED", "allergies": ["PEANUT"], "budget_level": "UNSPECIFIED"}
    )
    response = await post(synthetic_advice)

    assert response.status_code == 200
    body = response.json()
    card = next(card for card in load_retrieval_corpus().cards if card.card_id == "ALLERGY_LABELS")
    assert body["status"] == "GENERAL_ONLY"
    assert body["recommendations"] == [card.text_fr]
    assert body["source_ids"] == [card.source_id]
    assert body["metadata"]["provider"] == "static"
    assert body["metadata"]["model"] == "retrieval-v1"
    assert body["metadata"]["knowledge_version"] == "1.1"
    assert body["days"] == []


@pytest.mark.anyio
async def test_referral_has_priority_and_emits_no_retrieved_sources(synthetic_advice):
    synthetic_advice["nutrition_profile"]["screening"]["concerning_symptoms"] = "yes"
    response = await post(synthetic_advice)

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "REFERRED"
    assert body["recommendations"] == []
    assert body["source_ids"] == []
