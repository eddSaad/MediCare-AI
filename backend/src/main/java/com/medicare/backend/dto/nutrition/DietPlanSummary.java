package com.medicare.backend.dto.nutrition;

import com.medicare.backend.nutrition.NutritionRequest.PlanType;
import com.medicare.backend.nutrition.NutritionResponse.Status;

import java.time.Instant;

public record DietPlanSummary(
        Long id,
        Long assessmentId,
        PlanType planType,
        Status status,
        long profileVersion,
        boolean stale,
        boolean syntheticDemo,
        Instant createdAt
) {}
