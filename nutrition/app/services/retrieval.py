import math
import re
import unicodedata
from collections import Counter
from dataclasses import dataclass

from app.knowledge.datasets import StaticAdvice
from app.knowledge.retrieval_corpus import RetrievalCard, RetrievalCorpus, Topic
from app.schemas.request import NutritionProfile

TOPIC_TERMS: dict[Topic, str] = {
    "prevention": "prévention équilibre diversité variété",
    "vegetarian": "végétarien végétalien végétal protéines végétales",
    "budget": "budget choix locaux disponibilité abordable",
    "allergy": "allergie allergène étiquette composition contact croisé",
}
STOP_WORDS = frozenset({
    "au", "aux", "avec", "ce", "ces", "dans", "de", "des", "du", "en", "et",
    "la", "le", "les", "ou", "par", "pour", "que", "se", "sur", "un", "une", "vos",
})
FALLBACK_CARD_IDS = frozenset({"MINIMALLY_PROCESSED", "LOCAL_CHOICES"})


def tokens(text: str) -> list[str]:
    normalized = unicodedata.normalize("NFKD", text.casefold())
    plain = "".join(char for char in normalized if not unicodedata.combining(char))
    return [word for word in re.findall(r"[a-z]+", plain) if len(word) > 1 and word not in STOP_WORDS]


@dataclass(frozen=True)
class RetrievalHit:
    card: RetrievalCard
    score: float


class AdviceRetriever:
    def __init__(self, corpus: RetrievalCorpus) -> None:
        self.knowledge_version = corpus.knowledge_version
        documents = [
            Counter(tokens(" ".join([*card.search_terms, card.text_fr])))
            for card in corpus.cards
        ]
        frequencies = Counter(term for document in documents for term in document)
        self._idf = {
            term: math.log((1 + len(documents)) / (1 + frequency)) + 1
            for term, frequency in frequencies.items()
        }
        self._index = [
            (card, self._vector(document)) for card, document in zip(corpus.cards, documents, strict=True)
        ]

    def _vector(self, counts: Counter[str]) -> dict[str, float]:
        weights = {
            term: count * self._idf[term] for term, count in counts.items() if term in self._idf
        }
        norm = math.sqrt(sum(weight * weight for weight in weights.values()))
        return {term: weight / norm for term, weight in weights.items()} if norm else {}

    def search(
        self,
        query: str,
        *,
        topics: set[Topic] | None = None,
        clear_screening: bool = False,
        no_declared_allergies: bool = False,
        top_k: int = 3,
        minimum_score: float = 0.15,
    ) -> list[RetrievalHit]:
        if top_k < 1 or not 0 < minimum_score <= 1:
            raise ValueError("Invalid retrieval threshold or result limit")

        query_vector = self._vector(Counter(tokens(query)))
        hits = []
        for card, vector in self._index:
            if topics is not None and card.topic not in topics:
                continue
            if card.requires_clear_screening and not clear_screening:
                continue
            if card.requires_no_declared_allergies and not no_declared_allergies:
                continue

            score = sum(weight * vector.get(term, 0.0) for term, weight in query_vector.items())
            if score >= minimum_score:
                hits.append(RetrievalHit(card, min(score, 1.0)))
        hits.sort(key=lambda hit: (-hit.score, hit.card.card_id))
        return hits[:top_k]


@dataclass(frozen=True)
class SelectedAdvice:
    texts: list[str]
    source_ids: list[str]
    knowledge_version: str
    model: str


def advice_topics(profile: NutritionProfile) -> set[Topic]:
    topics: set[Topic] = set()
    if {"BALANCED", "PREVENTION"}.intersection(profile.objectives):
        topics.add("prevention")
    if {"VEGAN", "VEGETARIAN"}.intersection(code.upper() for code in profile.dietary_restrictions):
        topics.add("vegetarian")
    if profile.budget_level == "LOW":
        topics.add("budget")
    if profile.allergy_status != "NONE":
        topics.add("allergy")
    return topics


def select_general_advice(
    profile: NutritionProfile | None, retriever: AdviceRetriever | None, fallback: StaticAdvice
) -> SelectedAdvice:
    if profile is not None and retriever is not None:
        topics = advice_topics(profile)
        if topics:
            screening = profile.screening
            hits = retriever.search(
                " ".join(TOPIC_TERMS[topic] for topic in sorted(topics)),
                topics=topics,
                clear_screening=screening is not None and all(
                    answer == "no" for answer in screening.model_dump().values()
                ),
                no_declared_allergies=profile.allergy_status == "NONE",
            )
            if hits:
                return SelectedAdvice(
                    texts=[hit.card.text_fr for hit in hits],
                    source_ids=list(dict.fromkeys(hit.card.source_id for hit in hits)),
                    knowledge_version=retriever.knowledge_version,
                    model="retrieval-v1",
                )

    cards = [card for card in fallback.advice if card.advice_id in FALLBACK_CARD_IDS]
    return SelectedAdvice(
        texts=[card.text_fr for card in cards],
        source_ids=list(dict.fromkeys(card.source_id for card in cards)),
        knowledge_version=fallback.knowledge_version,
        model="rules-v1",
    )
