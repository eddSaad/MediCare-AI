from app.services.processing.data_cleaning import clean
from app.services.processing.data_transformation import run as run_transformation
from app.services.processing.data_validation import validate


def run_pipeline():
    print("Step 1/3: validation")
    if not validate():
        raise RuntimeError("Data validation failed, processing stopped")

    print("Step 2/3: cleaning")
    clean()

    print("Step 3/3: transformation")
    run_transformation()

    print("Processing completed.")