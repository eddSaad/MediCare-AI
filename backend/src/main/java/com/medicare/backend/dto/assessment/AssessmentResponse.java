package com.medicare.backend.dto.assessment;

import com.medicare.backend.entity.RiskAssessment;
import com.medicare.backend.entity.enums.RiskLabel;
import com.medicare.backend.prediction.StaticPredictionClient;

import java.time.Instant;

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
                HealthRecordResponse.from(a.getHealthRecord())
        );
    }
}
