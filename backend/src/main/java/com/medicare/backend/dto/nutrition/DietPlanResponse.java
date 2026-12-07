package com.medicare.backend.dto.nutrition;

import com.medicare.backend.nutrition.NutritionResponse;

import java.time.Instant;

public record DietPlanResponse(
        DietPlanSummary plan,
        NutritionDemoResponse recommendation,
        Provenance provenance
) {
    public record Provenance(
            String schemaVersion, String model, String engineVersion, String rulesVersion,
            String promptVersion, String knowledgeVersion, String catalogVersion, Instant generatedAt
    ) {}

    public static DietPlanResponse from(DietPlanSummary plan, NutritionResponse response) {
        var metadata = response.metadata();
        return new DietPlanResponse(
                plan, NutritionDemoResponse.from(response, plan != null),
                new Provenance(response.schemaVersion(), metadata.model(), metadata.engineVersion(),
                        metadata.rulesVersion(), metadata.promptVersion(), metadata.knowledgeVersion(),
                        metadata.catalogVersion(), metadata.generatedAt())
        );
    }
}
