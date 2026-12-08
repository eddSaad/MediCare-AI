from datetime import date
from typing import Literal, Self

from pydantic import Field, HttpUrl, model_validator

from app.knowledge.datasets import DATA_DIRECTORY, AdviceSource, DatasetModel, Text
from app.schemas.request import Code

Topic = Literal["prevention", "vegetarian", "budget", "allergy"]


class CorpusSource(AdviceSource):
    retrieved_on: date
    reuse_policy_url: HttpUrl


class RetrievalCard(DatasetModel):
    card_id: Code
    source_id: Code
    topic: Topic
    search_terms: list[Text] = Field(min_length=1)
    text_fr: Text
    requires_clear_screening: bool = False
    requires_no_declared_allergies: bool = False


class RetrievalCorpus(DatasetModel):
    knowledge_version: Literal["1.1"]
    language: Literal["fr"]
    population: Literal["general_adult"]
    review_status: Literal["source_checked_professional_review_pending"]
    sources: list[CorpusSource] = Field(min_length=1)
    cards: list[RetrievalCard] = Field(min_length=1)

    @model_validator(mode="after")
    def validate_references(self) -> Self:
        source_ids = {source.source_id for source in self.sources}
        card_ids = {card.card_id for card in self.cards}
        if len(source_ids) != len(self.sources) or len(card_ids) != len(self.cards):
            raise ValueError("Corpus source and card IDs must be unique")
        if any(card.source_id not in source_ids for card in self.cards):
            raise ValueError("Corpus card references an unknown source")
        return self


def load_retrieval_corpus() -> RetrievalCorpus:
    path = DATA_DIRECTORY / "retrieval_corpus.json"
    return RetrievalCorpus.model_validate_json(path.read_bytes())
