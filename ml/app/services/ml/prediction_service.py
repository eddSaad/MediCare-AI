import pandas as pd
from uuid import uuid4

from app.services.ml.feature_processor import process_features
from app.services.ml.model_loader import load_model
from app.services.ml.schemas import PredictionResponse


model_bundle = load_model()

model = model_bundle["model"]
threshold = model_bundle["threshold"]
features = model_bundle["features"]


def classify_risk(probability: float) -> str:
    if probability < 0.30:
        return "low"
    elif probability < 0.60:
        return "medium"
    return "high"


def predict(request) -> PredictionResponse:

    processed_features = process_features(request)

    input_data = pd.DataFrame(
        [[processed_features[feature] for feature in features]],
        columns=features
    )

    probability = float(model.predict_proba(input_data)[0][1])

    risk_label = classify_risk(probability)

    return PredictionResponse(
        prediction_id=uuid4(),
        model_name="diabetes-risk",
        model_version="1",
        risk_label=risk_label,
        probability=probability
    )