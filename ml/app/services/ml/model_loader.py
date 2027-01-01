import os
from pathlib import Path

import joblib


# Repository root: models/ is next to ml/
DEFAULT_MODEL_PATH = (
    Path(__file__).resolve().parents[4]
    / "models"
    / "diabetes_risk_model.joblib"
)


def get_model_path() -> Path:
    return Path(os.getenv("MODEL_PATH") or DEFAULT_MODEL_PATH)


def load_model():
    model_path = get_model_path()

    if not model_path.is_file():
        raise FileNotFoundError(
            f"Model file not found: {model_path}"
        )

    bundle = joblib.load(model_path)

    return {
        "model": bundle["model"],
        "threshold": bundle["threshold"],
        "features": bundle["features"],
        "sklearn_version": bundle["sklearn_version"]
    }
