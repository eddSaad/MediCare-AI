from fastapi import Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.services.ml.prediction_service import ModelUnavailableError


def error_response(status_code: int, code: str, message: str, details: list | None = None) -> JSONResponse:
    error = {"code": code, "message": message}
    if details is not None:
        error["details"] = details
    return JSONResponse(status_code=status_code, content={"error": error})


async def validation_error(_: Request, exc: RequestValidationError) -> JSONResponse:
    # FastAPI's default body repeats the input: keep only the field and the rule, never the patient's values
    details = [
        {
            "field": ".".join(str(part) for part in error["loc"] if part != "body") or "body",
            "rule": error["type"],
            "message": error["msg"]
        }
        for error in exc.errors()
    ]
    return error_response(422, "validation_error", "Request validation failed", details)


async def model_unavailable(_: Request, exc: ModelUnavailableError) -> JSONResponse:
    return error_response(503, "no_deployed_model", "The prediction model is not available")
