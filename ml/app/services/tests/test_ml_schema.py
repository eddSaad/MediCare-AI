from app.services.ml.schemas import PredictionRequest

patient = {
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
    "sleep_hours": 9.5,
    "ever_smoked": "yes",
    "current_smoking": "not_at_all",
    "vigorous_activity_frequency": 3,
    "vigorous_activity_unit": "week",
    "vigorous_activity_minutes": 45,
    "hba1c": 5.6,
    "fasting_glucose": 113
}

request = PredictionRequest(**patient)

print(request)