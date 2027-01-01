import pytest

from app.services.ml.schemas import PredictionRequest
from app.services.ml.prediction_service import init_model
from app.services.ml.prediction_service import predict
from app.services.ml.prediction_service import classify_risk


@pytest.mark.parametrize(
    "probability, expected",
    [(0, "low"), (0.2999, "low"), (0.30, "medium"), (0.5999, "medium"), (0.60, "high"), (1, "high")],
)
def test_risk_limits(probability, expected):
    assert classify_risk(probability) == expected


def test_prediction():
    assert init_model()

    request = PredictionRequest(
        age=45,
        gender="male",
        education_level="baccalaureat",
        height_cm=175,
        weight_kg=80,
        waist_cm=90,
        hip_cm=100,
        told_high_blood_pressure="yes",
        told_high_cholesterol="no",
        taking_cholesterol_medication="no",
        sleep_hours=7,
        ever_smoked="no",
        vigorous_activity_frequency=0,
        hba1c=5.5,
        fasting_glucose=95
    )

    result = predict(request)

    print("Prediction result:", result.model_dump(mode="json"))

    assert 0 <= result.probability <= 1
    assert result.risk_label in ["low", "medium", "high"]
    assert result.model_name == "diabetes_risk_model"
    assert result.model_version == "1.0.0"
    assert result.prediction_id is not None


if __name__ == "__main__":
    test_prediction()
    print("Prediction test passed!")