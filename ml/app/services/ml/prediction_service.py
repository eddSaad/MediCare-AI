import logging

import pandas as pd
from uuid import uuid4

from app.services.ml.constants import (
    LOW_MEDIUM_THRESHOLD,
    MEDIUM_HIGH_THRESHOLD,
    MODEL_NAME,
    MODEL_VERSION
)
from app.services.ml.feature_processor import process_features
from app.services.ml.model_loader import load_model
from app.services.ml.schemas import PredictionResponse


logger = logging.getLogger(__name__)

model_bundle = None


class ModelUnavailableError(RuntimeError):
    """No model is loaded, so no score can be given."""


def init_model() -> bool:
    """Load the model once, at startup. The API still starts without it and answers 503."""
    global model_bundle

    try:
        model_bundle = load_model()
    except Exception as exc:
        model_bundle = None
        logger.error("Model not loaded: %s: %s", type(exc).__name__, exc)

    return is_model_ready()


def is_model_ready() -> bool:
    return model_bundle is not None


def classify_risk(probability: float) -> str:
    if probability < LOW_MEDIUM_THRESHOLD:
        return "low"
    elif probability < MEDIUM_HIGH_THRESHOLD:
        return "medium"
    return "high"


def predict(request) -> PredictionResponse:

    if model_bundle is None:
        raise ModelUnavailableError("No model is loaded")

    features = model_bundle["features"]
    processed_features = process_features(request)

    input_data = pd.DataFrame(
        [[processed_features[feature] for feature in features]],
        columns=features
    )

    probability = float(model_bundle["model"].predict_proba(input_data)[0][1])

    risk_label = classify_risk(probability)

    return PredictionResponse(
        prediction_id=uuid4(),
        model_name=MODEL_NAME,
        model_version=MODEL_VERSION,
        risk_label=risk_label,
        probability=probability
    )
