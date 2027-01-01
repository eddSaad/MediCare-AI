package com.medicare.backend.nutrition;

import com.medicare.backend.dto.nutrition.NutritionProfileData;
import com.medicare.backend.entity.HealthRecord;
import com.medicare.backend.entity.RiskAssessment;
import com.medicare.backend.nutrition.NutritionRequest.AssessmentSource;
import com.medicare.backend.nutrition.NutritionRequest.PlanType;
import com.medicare.backend.prediction.StaticPredictionClient;

import java.util.UUID;

/** Builds the Nutrition request from what the user saved: assessment, its health record and nutrition profile. */
public final class NutritionRequestMapper {

    private NutritionRequestMapper() {
    }

    public static NutritionRequest toRequest(PlanType planType, RiskAssessment assessment, NutritionProfileData profile) {
        return new NutritionRequest(
                "1.0", UUID.randomUUID().toString(), NutritionRequest.DataMode.REAL, profile.language(), planType,
                patient(assessment.getHealthRecord()), assessment(assessment), profile(profile)
        );
    }

    private static NutritionRequest.Patient patient(HealthRecord r) {
        return new NutritionRequest.Patient(
                r.getAge(), r.getGender(), r.getHeightCm(), r.getWeightKg(), r.getBmi(),
                r.getHba1c(), r.getFastingGlucose()
        );
    }

    // The static placeholder is not a real result: the Nutrition service gives general advice only
    private static NutritionRequest.Assessment assessment(RiskAssessment a) {
        boolean preview = StaticPredictionClient.MODEL_NAME.equals(a.getModelName());
        return new NutritionRequest.Assessment(
                preview ? AssessmentSource.STATIC : AssessmentSource.REMOTE, preview, a.getRiskLabel(),
                a.getProbability(), a.getModelName(), a.getModelVersion(), a.getCreatedAt()
        );
    }

    private static NutritionRequest.Profile profile(NutritionProfileData p) {
        var s = p.screening();
        return new NutritionRequest.Profile(
                p.objectives(), p.allergyStatus(), p.allergies(), p.dietaryRestrictions(), p.dislikedFoods(),
                p.budgetLevel(), p.budgetMad() == null ? null : p.budgetMad().doubleValue(), p.cuisine(),
                p.cookingTimeMinutes(), p.mealsPerDay(),
                new NutritionRequest.Screening(
                        s.diagnosedDiabetes(), s.pregnancy(), s.kidneyDisease(), s.eatingDisorder(),
                        s.hypoglycemiaRiskMedication(), s.concerningSymptoms(), s.otherMedicalCondition()
                )
        );
    }
}
