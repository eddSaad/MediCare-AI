"""Data pipeline: download NHANES to S3, then validate, clean and transform it.

Run from ml/ with AWS credentials: python -m app.services.processing.run
"""
from app.services.ingestion.download_nhanes import main as download_nhanes
from app.services.processing.pipeline import run_pipeline


def main():
    print("Checking NHANES datasets in S3...")
    download_nhanes()
    print("NHANES ingestion completed.")

    print("Start processing pipeline...")
    run_pipeline()
    print("Processing pipeline completed.")


if __name__ == "__main__":
    main()
