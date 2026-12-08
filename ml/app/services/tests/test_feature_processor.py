from app.services.ml.schemas import PredictionRequest
from app.services.ml.feature_processor import process_features


def test_process_features():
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

    features = process_features(request)

    print(features)

    assert features["RIDAGEYR"] == 45
    assert features["RIAGENDR"] == 1
    assert features["BPQ020"] == 1
    assert features["BPQ080"] == 2
    assert features["DMDEDUC2"] == 3
    assert round(features["WHR"], 2) == 0.90
    assert "BMI_self" in features

    assert len(features) == 7


if __name__ == "__main__":
    test_process_features()
    print("Feature processor test passed!")