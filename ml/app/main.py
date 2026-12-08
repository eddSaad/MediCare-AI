from fastapi import FastAPI
from contextlib import asynccontextmanager

from app.services.processing.pipeline import run_pipeline
from app.services.ingestion.download_nhanes import main as download_nhanes
from app.services.ml.routes import router as prediction_router


@asynccontextmanager
async def lifespan(app: FastAPI):
    print("Checking NHANES datasets in S3...")
    download_nhanes()
    print("NHANES ingestion completed.")

    print("Start processing pipeline...")
    run_pipeline()
    print("Processing pipeline completed.")

    yield

    print("Shutting down application...")


app = FastAPI(
    title="MediCare AI",
    description="Diabetes Risk Prediction API",
    version="1.0.0",
    lifespan=lifespan
)


app.include_router(prediction_router)


@app.get("/")
def root():
    return {"message": "Welcome to MediCare AI"}