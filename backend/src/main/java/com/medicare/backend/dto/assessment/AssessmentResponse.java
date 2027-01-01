package com.medicare.backend.dto.assessment;

import com.medicare.backend.entity.HealthRecord;
import com.medicare.backend.entity.RiskAssessment;
import com.medicare.backend.entity.enums.LabTestType;
import com.medicare.backend.entity.enums.RiskLabel;
import com.medicare.backend.prediction.StaticPredictionClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public record AssessmentResponse(
        Long id,
        Instant createdAt,
        RiskLabel riskLabel,
        Double probability,
        String modelName,
        String modelVersion,
        String predictionId,
        // true while the static placeholder answers instead of a real model
        boolean preview,
        // Lab values in the diabetes range: shown whatever the score is, because the model ignores them
        List<LabTestType> diabetesRangeTests,
        HealthRecordResponse healthRecord
) {

    public static AssessmentResponse from(RiskAssessment a) {
        return new AssessmentResponse(
                a.getId(),
                a.getCreatedAt(),
                a.getRiskLabel(),
                a.getProbability(),
                a.getModelName(),
                a.getModelVersion(),
                a.getPredictionId(),
                StaticPredictionClient.MODEL_NAME.equals(a.getModelName()),
                diabetesRangeTests(a.getHealthRecord()),
                HealthRecordResponse.from(a.getHealthRecord())
        );
    }

    private static List<LabTestType> diabetesRangeTests(HealthRecord r) {
        List<LabTestType> tests = new ArrayList<>();
        if (LabTestType.HBA1C.inDiabetesRange(r.getHba1c())) tests.add(LabTestType.HBA1C);
        if (LabTestType.FASTING_GLUCOSE.inDiabetesRange(r.getFastingGlucose())) tests.add(LabTestType.FASTING_GLUCOSE);
        return tests;
    }
}
