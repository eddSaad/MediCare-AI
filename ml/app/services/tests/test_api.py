import json
import subprocess
import sys

import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.services.ml.constants import MODEL_NAME, MODEL_VERSION


URL = "/api/v1/predictions/diabetes"

PATIENT = {
    "age": 43,
    "gender": "male",
    "education_level": "university_degree",
    "height_cm": 178,
    "weight_kg": 84,
    "waist_cm": 95,
    "hip_cm": 99,
    "told_high_blood_pressure": "yes",
    "told_high_cholesterol": "no",
    "taking_cholesterol_medication": "no",
    "sleep_hours": 7,
    "ever_smoked": "no",
    "vigorous_activity_frequency": 0,
    "hba1c": 5.6,
    "fasting_glucose": 113
}


@pytest.fixture
def client():
    with TestClient(app) as test_client:
        yield test_client


@pytest.fixture(params=["missing", "corrupt"])
def client_without_model(request, monkeypatch, tmp_path):
    path = tmp_path / "model.joblib"
    if request.param == "corrupt":
        path.write_bytes(b"not a model")
    monkeypatch.setenv("MODEL_PATH", str(path))
    with TestClient(app) as test_client:
        yield test_client


def test_health_and_prediction(client):
    health = client.get("/health")
    assert health.status_code == 200
    assert health.json() == {
        "status": "ok",
        "model_name": MODEL_NAME,
        "model_version": MODEL_VERSION
    }

    response = client.post(URL, json=PATIENT)
    assert response.status_code == 200
    body = response.json()
    assert 0 < body["probability"] < 1
    assert body["model_name"] == MODEL_NAME
    assert body["model_version"] == MODEL_VERSION


def test_without_model_the_api_starts_and_answers_503(client_without_model):
    assert client_without_model.get("/health").status_code == 503

    response = client_without_model.post(URL, json=PATIENT)
    assert response.status_code == 503
    assert response.json()["error"]["code"] == "no_deployed_model"
    assert "probability" not in response.text


def test_hba1c_and_glucose_do_not_change_the_score(client):
    normal = client.post(URL, json=PATIENT).json()
    diabetic = client.post(URL, json=PATIENT | {"hba1c": 9, "fasting_glucose": 200}).json()

    assert diabetic["probability"] == normal["probability"]


@pytest.mark.parametrize(
    "change, field, secret",
    [
        ({"age": 987654}, "age", "987654"),
        ({"gender": "secret-value"}, "gender", "secret-value"),
        ({"weight_kg": "secret-value"}, "weight_kg", "secret-value"),
        # Model validators report the whole body as their input
        ({"ever_smoked": "yes", "weight_kg": 84.321}, "body", "84.321"),
    ],
)
def test_validation_errors_never_contain_values(client, change, field, secret):
    response = client.post(URL, json=PATIENT | change)

    assert response.status_code == 422
    assert secret not in response.text
    details = response.json()["error"]["details"]
    assert [detail["field"] for detail in details] == [field]
    assert set(details[0]) == {"field", "rule", "message"}


def test_api_does_not_load_the_data_pipeline():
    # A new interpreter, because other tests import these modules
    code = (
        "import json, sys, app.main;"
        "print(json.dumps([m for m in sys.modules"
        " if m == 'boto3' or m.startswith(('app.services.ingestion', 'app.services.processing'))]))"
    )
    result = subprocess.run([sys.executable, "-c", code], capture_output=True, text=True, check=True)

    assert json.loads(result.stdout) == []
