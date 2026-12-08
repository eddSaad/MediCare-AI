package com.medicare.backend.dto.nutrition;

import com.medicare.backend.nutrition.NutritionRequest.PlanType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record GeneratePlanRequest(
        @NotNull @Positive Long assessmentId,
        @NotNull PlanType planType,
        @NotNull @Positive Long profileVersion
) {}
