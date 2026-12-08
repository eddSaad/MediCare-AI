from fastapi import APIRouter, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.schemas.request import RecommendationRequest
from app.schemas.response import ErrorBody, ErrorDetail, ErrorResponse, RecommendationResponse
from app.services.recommendation import RecommendationFailure, RecommendationService

router = APIRouter(prefix="/api/v1/nutrition", tags=["Nutrition"])

VALIDATION_MESSAGES = {
    "missing": ("required", "Ce champ est obligatoire."),
    "extra_forbidden": ("unexpected_field", "Ce champ supplémentaire est refusé."),
    "json_invalid": ("invalid_json", "Le corps de la requête doit être un JSON valide."),
}


async def request_validation_error(
    _request: Request, exc: RequestValidationError
) -> JSONResponse:
    details = []
    for error in exc.errors():
        error_type = error["type"]
        location = error["loc"]
        if error_type == "json_invalid":
            location = ()
        elif error_type == "extra_forbidden":
            location = location[:-1]
        if location and location[0] == "body":
            location = location[1:]

        field = ".".join(str(part) for part in location) or "body"
        rule, message = VALIDATION_MESSAGES.get(
            error_type, ("invalid_value", "La valeur ne respecte pas le contrat.")
        )
        details.append(ErrorDetail(field=field, rule=rule, message=message))

    error = ErrorResponse(
        error=ErrorBody(code="validation_error", message="Requête invalide.", details=details)
    )
    return JSONResponse(status_code=422, content=error.model_dump(mode="json"))


@router.post(
    "/recommend",
    response_model=RecommendationResponse,
    responses={
        422: {"model": ErrorResponse, "description": "Invalid request"},
        502: {"model": ErrorResponse, "description": "Invalid recommendation output"},
        503: {"model": ErrorResponse, "description": "Recommendation service unavailable"},
        504: {"model": ErrorResponse, "description": "Recommendation service timed out"},
    },
    description="Evaluate a synthetic recommendation request when the mock demo is enabled.",
)
async def recommend(
    request: Request, payload: RecommendationRequest
) -> RecommendationResponse | JSONResponse:
    service: RecommendationService | None = request.app.state.recommendation_service
    if service is None:
        error = ErrorResponse(
            error=ErrorBody(
                code="nutrition_unavailable",
                message="Le moteur de recommandation est indisponible.",
            )
        )
        return JSONResponse(status_code=503, content=error.model_dump(mode="json", exclude_none=True))

    try:
        return await service.recommend(payload)
    except RecommendationFailure as failure:
        return JSONResponse(
            status_code=failure.status,
            content=failure.response.model_dump(mode="json", exclude_none=True),
        )
