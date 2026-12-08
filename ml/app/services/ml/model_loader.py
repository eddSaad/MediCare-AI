from pathlib import Path

import joblib


MODEL_PATH = (
    Path(__file__).resolve().parents[3]
    / "models"
    / "diabetes_risk_model.joblib"
)


def load_model():
    if not MODEL_PATH.exists():
        raise FileNotFoundError(
            f"Model file not found: {MODEL_PATH}"
        )

    bundle = joblib.load(MODEL_PATH)

    return {
        "model": bundle["model"],
        "threshold": bundle["threshold"],
        "features": bundle["features"],
        "sklearn_version": bundle["sklearn_version"]
    }