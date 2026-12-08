from app.services.ml.schemas import (
    PredictionRequest,
    Gender,
    YesNo,
    EducationLevel
)


EDUCATION_MAPPING = {
    EducationLevel.LESS_THAN_PRIMARY: 1,
    EducationLevel.PRIMARY_SCHOOL: 1,
    EducationLevel.MIDDLE_SCHOOL: 2,
    EducationLevel.HIGH_SCHOOL_INCOMPLETE: 2,
    EducationLevel.BACCALAUREAT: 3,
    EducationLevel.UNIVERSITY_INCOMPLETE_OR_SHORT_CYCLE: 4,
    EducationLevel.UNIVERSITY_DEGREE: 5
}


def process_features(request: PredictionRequest) -> dict:

    height_in = request.height_cm / 2.54
    weight_lb = request.weight_kg / 0.45359237

    bmi = 703 * weight_lb / (height_in ** 2)
    whr = request.waist_cm / request.hip_cm

    return {
        "RIDAGEYR": request.age,
        "RIAGENDR": 1 if request.gender == Gender.MALE else 2,
        "BMI_self": bmi,
        "BPQ020": 1 if request.told_high_blood_pressure == YesNo.YES else 2,
        "WHR": whr,
        "BPQ080": 1 if request.told_high_cholesterol == YesNo.YES else 2,
        "DMDEDUC2": EDUCATION_MAPPING[request.education_level]
    }