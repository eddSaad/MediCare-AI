import asyncio
from collections.abc import Callable
from dataclasses import dataclass
from datetime import datetime, timedelta

from app.knowledge.datasets import FoodCatalog, StaticAdvice
from app.providers.base import (
    CandidateIngredient,
    GenerationContext,
    GenerationPreferences,
    InvalidProviderOutput,
    ProviderUnavailable,
    RecommendationProvider,
)
from app.schemas.request import RecommendationRequest
from app.schemas.response import (
    ErrorBody,
    ErrorDetail,
    ErrorResponse,
    GeneralOnlyResponse,
    MealSlot,
    RecommendationMetadata,
    RecommendationResponse,
    ReferredResponse,
    ResponseErrorCode,
    ValidPlanResponse,
)
from app.services.nutrition import NutritionCalculator
from app.services.retrieval import AdviceRetriever, select_general_advice
from app.validators.constraints import select_candidates
from app.validators.eligibility import assess_eligibility
from app.validators.plan import DraftPlan, reject_allergens, validate_draft

DEFAULT_SLOTS: tuple[MealSlot, ...] = ("breakfast", "lunch", "dinner")
DEMO_WARNING = "Démonstration synthétique. Les portions de test ne constituent pas des conseils personnalisés."
# The API accepts any cuisine code. Only known ones leave the service, so a free value cannot carry health data.
SHARED_CUISINES = frozenset({"moroccan"})


class RecommendationFailure(Exception):
    def __init__(
        self, status: int, code: ResponseErrorCode, message: str, detail: ErrorDetail | None = None
    ) -> None:
        super().__init__(message)
        self.status = status
        self.response = ErrorResponse(
            error=ErrorBody(code=code, message=message, details=[detail] if detail else None)
        )


@dataclass(frozen=True)
class RecommendationService:
    provider: RecommendationProvider
    catalogue: FoodCatalog
    advice: StaticAdvice
    clock: Callable[[], datetime]
    assessment_max_age: timedelta
    timeout_seconds: float
    engine_version: str
    retriever: AdviceRetriever | None = None
    nutrition: NutritionCalculator | None = None
    accepts_synthetic: bool = True
    accepts_real: bool = False

    async def recommend(self, request: RecommendationRequest) -> RecommendationResponse:
        if request.data_mode == "real" and not self.accepts_real:
            raise RecommendationFailure(
                422, "validation_error", "La démonstration accepte seulement les données synthétiques.",
                ErrorDetail(
                    field="data_mode", rule="synthetic_only", message="Utilisez une fixture synthétique."
                ),
            )

        if request.data_mode == "synthetic" and not self.accepts_synthetic:
            raise RecommendationFailure(
                422, "validation_error", "Les données synthétiques ne sont pas acceptées.",
                ErrorDetail(field="data_mode", rule="real_only", message="Utilisez des données réelles."),
            )
        mode_warnings = [DEMO_WARNING] if request.data_mode == "synthetic" else []

        now = self.clock()
        decision = assess_eligibility(
            request, now=now, assessment_max_age=self.assessment_max_age, allow_synthetic_demo=True
        )

        metadata = RecommendationMetadata(
            provider="static",
            model="rules-v1",
            engine_version=self.engine_version,
            rules_version="1.0",
            prompt_version="not_used",
            knowledge_version=self.advice.knowledge_version,
            catalog_version=self.catalogue.catalog_version,
            generated_at=now,
            data_mode=request.data_mode,
        )
        if decision.outcome == "REFERRED":
            return ReferredResponse(
                schema_version=request.schema_version, request_id=request.request_id,
                plan_type=request.plan_type, language=request.language, status="REFERRED",
                warnings=mode_warnings, reason_codes=list(decision.reason_codes),
                message=decision.message_fr, metadata=metadata,
            )
        if decision.outcome == "GENERAL_ONLY":
            selected_advice = select_general_advice(
                request.nutrition_profile, self.retriever, self.advice
            )
            advice_metadata = RecommendationMetadata.model_validate({
                **metadata.model_dump(),
                "model": selected_advice.model,
                "knowledge_version": selected_advice.knowledge_version,
            })
            return GeneralOnlyResponse(
                schema_version=request.schema_version, request_id=request.request_id,
                plan_type=request.plan_type, language=request.language, status="GENERAL_ONLY",
                recommendations=selected_advice.texts,
                warnings=mode_warnings,
                source_ids=selected_advice.source_ids,
                reason_codes=list(decision.reason_codes),
                message=decision.message_fr,
                metadata=advice_metadata,
            )
        if decision.outcome == "CLARIFICATION_REQUIRED":
            self._require_clarification(decision.reason_codes[0], decision.message_fr)

        profile = request.nutrition_profile
        if profile is None or request.plan_type == "advice":
            raise RecommendationFailure(422, "validation_error", "Le profil nutritionnel est incomplet.")

        selection = select_candidates(profile, self.catalogue)
        if selection.reason_code:
            self._require_clarification(selection.reason_code, selection.message_fr)

        slots = DEFAULT_SLOTS + ("snack",) if profile.meals_per_day == 4 else DEFAULT_SLOTS
        context = GenerationContext(
            day_count=1 if request.plan_type == "daily" else 7, slots=slots,
            candidates=tuple(CandidateIngredient.from_food(food) for food in selection.candidates),
            preferences=GenerationPreferences(
                cuisine=profile.cuisine if profile.cuisine in SHARED_CUISINES else None,
                budget_level=profile.budget_level,
                cooking_time_minutes=profile.cooking_time_minutes,
            ),
        )

        try:
            draft = await asyncio.wait_for(
                self.provider.generate(context, DraftPlan.model_json_schema()),
                timeout=self.timeout_seconds,
            )
        except TimeoutError:
            raise RecommendationFailure(504, "nutrition_timeout", "Le délai de génération a expiré.") from None
        except InvalidProviderOutput:
            raise RecommendationFailure(502, "nutrition_invalid_output", "La sortie de génération a été refusée.") from None
        except ProviderUnavailable:
            raise RecommendationFailure(503, "nutrition_unavailable", "Le moteur de recommandation est indisponible.") from None

        try:
            days = validate_draft(draft, context, selection)
            reject_allergens(days, profile, self.catalogue)
            warnings = [*mode_warnings, "Vérifiez les étiquettes et les risques de contact croisé."]
            if self.nutrition is not None:
                days = self.nutrition.enrich(days)
                warnings.append(
                    "Les estimations utilisent les formes USDA indiquées, avant préparation."
                )
            plan_metadata = RecommendationMetadata.model_validate(
                {
                    **metadata.model_dump(),
                    "provider": self.provider.name,
                    "model": self.provider.model,
                    "prompt_version": getattr(self.provider, "prompt_version", "not_used"),
                }
            )
            return ValidPlanResponse(
                schema_version=request.schema_version, request_id=request.request_id,
                plan_type=request.plan_type, language=request.language, status="VALID",
                days=days,
                warnings=warnings,
                metadata=plan_metadata,
            )
        except ValueError:
            raise RecommendationFailure(502, "nutrition_invalid_output", "La sortie de génération a été refusée.") from None

    @staticmethod
    def _require_clarification(reason: str, message: str | None) -> None:
        raise RecommendationFailure(
            422, "validation_error", "Le profil nutritionnel doit être précisé.",
            ErrorDetail(
                field="nutrition_profile", rule=reason,
                message=message or "Confirmez votre profil nutritionnel.",
            ),
        )
