import logging
from contextlib import asynccontextmanager
from typing import Annotated

from fastapi import FastAPI
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, StringConstraints

from rag.chain import answer
from rag.embeddings import get_embeddings

logger = logging.getLogger("uvicorn.error")


class AskRequest(BaseModel):
    question: Annotated[
        str, StringConstraints(strip_whitespace=True, min_length=3, max_length=500)
    ]


class SourceResponse(BaseModel):
    document: str
    page: int


class AskResponse(BaseModel):
    answer: str
    sources: list[SourceResponse]


def error(status: int, code: str, message: str) -> JSONResponse:
    return JSONResponse({"error": {"code": code, "message": message}}, status_code=status)


@asynccontextmanager
async def lifespan(app: FastAPI):
    get_embeddings()  # load the model before the first question
    yield


app = FastAPI(title="MediCare AI RAG", lifespan=lifespan)


@app.exception_handler(RequestValidationError)
async def invalid_request(request, exc):
    # The default body repeats the question
    return error(422, "validation_error", "The question must have 3 to 500 characters.")


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post("/ask", response_model=AskResponse)
def ask(body: AskRequest):
    try:
        result = answer(body.question)
        return AskResponse(
            answer=result.text,
            sources=[SourceResponse(document=s.document, page=s.page) for s in result.sources],
        )
    except Exception as exc:
        # Database, network or Gemini failure. The message may contain the question: log the type only.
        status = getattr(exc, "code", None) or getattr(exc.__cause__, "code", None)
        logger.error(
            "Answer failed: %s (status %s)",
            type(exc).__name__, status if isinstance(status, int) else "none",
        )
        return error(503, "rag_unavailable", "The assistant is unavailable.")
