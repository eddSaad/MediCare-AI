"""Fake LLM, search and database: no Gemini key, PDF, model or network needed."""

import logging

import pytest
from fastapi.testclient import TestClient
from langchain_core.documents import Document

from rag import api, chain, embeddings, llm, vectorstore
from rag.chain import RagAnswer
from rag.config import Settings

DOCS = [
    Document(page_content="Marcher 30 minutes par jour.", metadata={"source": "guide.pdf", "page_number": 31}),
    Document(page_content="Autre extrait.", metadata={"source": "guide.pdf", "page_number": 12}),
    Document(page_content="Suite de la page 31.", metadata={"source": "guide.pdf", "page_number": 31}),
]


class FakeLLM:
    def __init__(self, result):
        self.result = result
        self.messages = []

    def with_structured_output(self, schema):
        assert schema is RagAnswer
        return self

    def invoke(self, messages):
        self.messages.append(messages)
        if isinstance(self.result, Exception):
            raise self.result
        return self.result


@pytest.fixture
def ask(monkeypatch):
    """Ask through the API with a chosen LLM result."""
    monkeypatch.setattr(api, "get_embeddings", lambda: None)
    monkeypatch.setattr(chain, "retrieve", lambda question, k: [(d, 0.1) for d in DOCS])

    def call(result, question="Quelle activité physique ?"):
        fake = FakeLLM(result)
        monkeypatch.setattr(chain, "get_llm", lambda: fake)
        with TestClient(api.app) as client:
            return client.post("/ask", json={"question": question}), fake

    return call


def reply(text="Marchez chaque jour.", used=(1,)):
    return RagAnswer(question_language="français", answer=text, used_excerpts=list(used))


def test_answer_has_only_the_pages_used_once_and_sorted(ask):
    response, fake = ask(reply(used=[3, 2, 1, 1, 99, 0]))

    assert response.status_code == 200
    assert response.json() == {
        "answer": "Marchez chaque jour.",
        "sources": [{"document": "guide.pdf", "page": 12}, {"document": "guide.pdf", "page": 31}],
    }
    system, human = fake.messages[0].to_messages()
    assert "[Extrait 1]\nMarcher 30 minutes par jour." in system.content
    assert human.content == "Quelle activité physique ?"


def test_answer_outside_the_guide_has_no_source(ask):
    response, _ = ask(reply("Le guide n'en parle pas.", used=[]))

    assert response.json() == {"answer": "Le guide n'en parle pas.", "sources": []}


def test_arabic_is_kept(ask):
    response, fake = ask(reply("امشِ كل يوم."), "ما هو النشاط البدني المناسب؟")

    assert response.json()["answer"] == "امشِ كل يوم."
    assert fake.messages[0].to_messages()[1].content == "ما هو النشاط البدني المناسب؟"


def test_prompt_forbids_personal_doses():
    assert "ne donne pas de dose personnalisée" in chain.SYSTEM


@pytest.mark.parametrize("question", ["ab", "   ab   ", "x" * 501, None])
def test_invalid_question_is_refused_without_repeating_it(ask, question):
    response, fake = ask(reply(), question)

    assert response.status_code == 422
    assert response.json()["error"] == {
        "code": "validation_error", "message": "The question must have 3 to 500 characters.",
    }
    assert fake.messages == []


@pytest.mark.parametrize("question", ["abc", "x" * 500])
def test_question_limits_are_accepted(ask, question):
    assert ask(reply(), question)[0].status_code == 200


@pytest.mark.parametrize("failure", [RuntimeError("private question text"), None])
def test_llm_failure_is_a_503_and_never_logs_the_question(ask, caplog, failure):
    with caplog.at_level(logging.INFO):
        response, _ = ask(failure, "private question text")

    assert response.status_code == 503
    assert response.json()["error"]["code"] == "rag_unavailable"
    assert "Answer failed" in caplog.text
    assert "private question text" not in caplog.text + response.text


def test_health(monkeypatch):
    monkeypatch.setattr(api, "get_embeddings", lambda: None)
    with TestClient(api.app) as client:
        assert client.get("/health").json() == {"status": "ok"}


def test_model_and_store_are_created_once(monkeypatch):
    created = []
    monkeypatch.setattr(embeddings, "SentenceTransformer", lambda name: created.append("model"))
    monkeypatch.setattr(vectorstore, "PGVector", lambda **options: created.append("store") or object())
    embeddings.get_embeddings.cache_clear()
    vectorstore.get_vectorstore.cache_clear()
    try:
        assert vectorstore.get_vectorstore() is vectorstore.get_vectorstore()
        assert created == ["model", "store"]
    finally:
        embeddings.get_embeddings.cache_clear()
        vectorstore.get_vectorstore.cache_clear()


def test_gemini_key_comes_from_the_secret_file(monkeypatch, tmp_path):
    monkeypatch.delenv("LLM_API_KEY", raising=False)
    (tmp_path / "llm_api_key").write_text("fake-key\n")
    settings = Settings(_env_file=None, _secrets_dir=tmp_path)
    monkeypatch.setattr(llm, "settings", settings)
    llm.get_llm.cache_clear()
    try:
        assert llm.get_llm().google_api_key.get_secret_value() == "fake-key"
        assert "fake-key" not in repr(settings)
    finally:
        llm.get_llm.cache_clear()
