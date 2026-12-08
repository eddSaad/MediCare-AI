from collections.abc import Callable
from datetime import datetime, timedelta, timezone
from typing import Literal

from fastapi import FastAPI
from fastapi.exceptions import RequestValidationError
from pydantic import BaseModel

from app.api.routes import request_validation_error, router
from app.config import Settings
from app.knowledge.composition import load_food_composition
from app.knowledge.datasets import load_food_catalog, load_static_advice
from app.knowledge.retrieval_corpus import load_retrieval_corpus
from app.providers.base import RecommendationProvider
from app.providers.mock import MockProvider
from app.services.nutrition import NutritionCalculator
from app.services.recommendation import RecommendationService
from app.services.retrieval import AdviceRetriever

SERVICE_VERSION = "0.1.0"


class HealthResponse(BaseModel):
    status: Literal["ok"] = "ok"
    version: str
    mode: Literal["mock"]


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


def create_app(
    settings: Settings | None = None,
    *,
    provider: RecommendationProvider | None = None,
    clock: Callable[[], datetime] = utc_now,
) -> FastAPI:
    settings = settings if settings is not None else Settings()
    show_docs = settings.app_env == "development"

    app = FastAPI(
        title="MediCare AI Nutrition",
        version=SERVICE_VERSION,
        openapi_url="/openapi.json" if show_docs else None,
        docs_url="/docs" if show_docs else None,
        redoc_url="/redoc" if show_docs else None,
    )

    @app.get("/health", response_model=HealthResponse)
    async def health() -> HealthResponse:
        return HealthResponse(version=SERVICE_VERSION, mode=settings.llm_provider)

    app.state.recommendation_service = None
    if settings.synthetic_demo_enabled and settings.synthetic_data_only:
        catalogue = load_food_catalog()
        app.state.recommendation_service = RecommendationService(
            provider=provider if provider is not None else MockProvider(),
            catalogue=catalogue,
            nutrition=NutritionCalculator(load_food_composition(), catalogue),
            advice=load_static_advice(),
            retriever=AdviceRetriever(load_retrieval_corpus()),
            clock=clock,
            assessment_max_age=timedelta(days=settings.demo_assessment_max_age_days),
            timeout_seconds=settings.llm_timeout_seconds,
            engine_version=SERVICE_VERSION,
        )

    app.include_router(router)
    app.add_exception_handler(RequestValidationError, request_validation_error)

    return app


app = create_app()
