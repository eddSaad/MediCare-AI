from collections.abc import AsyncIterator, Callable
from contextlib import asynccontextmanager
from datetime import datetime, timedelta, timezone
from typing import Literal

import httpx
from fastapi import FastAPI
from fastapi.exceptions import RequestValidationError
from pydantic import BaseModel

from app.api.routes import request_validation_error, router
from app.config import ProviderName, Settings
from app.knowledge.composition import load_food_composition
from app.knowledge.datasets import load_food_catalog, load_static_advice
from app.knowledge.retrieval_corpus import load_retrieval_corpus
from app.providers.base import RecommendationProvider
from app.providers.gemini import GeminiProvider
from app.providers.mock import MockProvider
from app.services.nutrition import NutritionCalculator
from app.services.recommendation import RecommendationService
from app.services.retrieval import AdviceRetriever

SERVICE_VERSION = "0.1.0"


class HealthResponse(BaseModel):
    status: Literal["ok"] = "ok"
    version: str
    mode: ProviderName


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


def create_app(
    settings: Settings | None = None,
    *,
    provider: RecommendationProvider | None = None,
    gemini_transport: httpx.AsyncBaseTransport | None = None,
    clock: Callable[[], datetime] = utc_now,
) -> FastAPI:
    settings = settings if settings is not None else Settings()
    show_docs = settings.app_env == "development"

    use_live_gemini = settings.llm_provider == "gemini" and provider is None

    def build_service(selected_provider: RecommendationProvider) -> RecommendationService:
        catalogue = load_food_catalog()
        return RecommendationService(
            provider=selected_provider,
            catalogue=catalogue,
            nutrition=NutritionCalculator(load_food_composition(), catalogue),
            advice=load_static_advice(),
            retriever=AdviceRetriever(load_retrieval_corpus()),
            clock=clock,
            assessment_max_age=timedelta(days=settings.demo_assessment_max_age_days),
            timeout_seconds=settings.llm_timeout_seconds,
            engine_version=SERVICE_VERSION,
            accepts_synthetic=settings.accepts_synthetic,
            accepts_real=settings.real_data_enabled,
        )

    @asynccontextmanager
    async def lifespan(app: FastAPI) -> AsyncIterator[None]:
        if not use_live_gemini:
            yield
            return

        async with httpx.AsyncClient(
            timeout=settings.llm_timeout_seconds, transport=gemini_transport
        ) as client:
            app.state.recommendation_service = build_service(
                GeminiProvider(
                    model=settings.llm_model.strip(),
                    api_key=settings.llm_api_key.get_secret_value(),
                    client=client,
                )
            )
            try:
                yield
            finally:
                app.state.recommendation_service = None

    app = FastAPI(
        lifespan=lifespan,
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
    if (settings.accepts_synthetic or settings.real_data_enabled) and not use_live_gemini:
        app.state.recommendation_service = build_service(
            provider if provider is not None else MockProvider()
        )

    app.include_router(router)
    app.add_exception_handler(RequestValidationError, request_validation_error)

    return app


app = create_app()
