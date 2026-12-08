from fastapi import APIRouter

from app.services.ml.schemas import (
    PredictionRequest,
    PredictionResponse
)
from app.services.ml.prediction_service import predict


router = APIRouter(
    prefix="/api/v1/predictions",
    tags=["Predictions"]
)


@router.post(
    "/diabetes",
    response_model=PredictionResponse
)
def predict_diabetes(request: PredictionRequest):
    return predict(request)