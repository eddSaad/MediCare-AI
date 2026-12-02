from fastapi import FastAPI

app = FastAPI(
    title="MediCare AI",
    description="Diabetes Risk Prediction API",
    version="1.0.0"
)


@app.get("/")
def root():
    return {"message": "Welcome to MediCare AI"}