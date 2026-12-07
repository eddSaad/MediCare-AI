from app.services.ml.model_loader import load_model


def test_load_model():
    bundle = load_model()

    assert bundle["model"] is not None
    assert bundle["threshold"] == 0.53
    assert len(bundle["features"]) == 7
    assert bundle["sklearn_version"] == "1.6.1"

    print("Model loaded successfully!")
    print("Threshold:", bundle["threshold"])
    print("Features:", bundle["features"])


if __name__ == "__main__":
    test_load_model()