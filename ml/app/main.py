from fastapi import FastAPI
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from contextlib import asynccontextmanager

from app.services.ml.constants import MODEL_NAME, MODEL_VERSION
from app.services.ml.errors import model_unavailable, validation_error
from app.services.ml.prediction_service import (
    ModelUnavailableError,
    init_model,
    is_model_ready
)
from app.services.ml.routes import router as prediction_router


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Only the model: the data pipeline is a separate command (app.services.processing.run)
    init_model()

    yield


app = FastAPI(
    title="MediCare AI",
    description="Diabetes Risk Prediction API",
    version="1.0.0",
    lifespan=lifespan
)


app.include_router(prediction_router)
app.add_exception_handler(RequestValidationError, validation_error)
app.add_exception_handler(ModelUnavailableError, model_unavailable)


@app.get("/")
def root():
    return {"message": "Welcome to MediCare AI"}


@app.get("/health")
def health():
    ready = is_model_ready()
    return JSONResponse(
        status_code=200 if ready else 503,
        content={
            "status": "ok" if ready else "model_unavailable",
            "model_name": MODEL_NAME,
            "model_version": MODEL_VERSION
        }
    )
