package com.medicare.backend.nutrition;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record NutritionResponse(
        String schemaVersion,
        String requestId,
        Status status,
        NutritionRequest.PlanType planType,
        String language,
        List<String> recommendations,
        List<Day> days,
        List<String> warnings,
        List<String> sourceIds,
        List<String> reasonCodes,
        String message,
        Metadata metadata
) {
    /** True when the saved profile was used. Plans saved before real mode came from a fictional patient. */
    public boolean usesProfile() {
        return metadata.dataMode() == NutritionRequest.DataMode.REAL;
    }

    /** True when the user must be told it is a demo: fictional patient, or meals from the mock provider. */
    public boolean isDemo() {
        return !usesProfile() || "mock".equals(metadata.provider());
    }

    public enum Status { VALID, GENERAL_ONLY, REFERRED }

    public record Day(Integer day, List<Meal> meals) {}

    public record Meal(
            String slot, String title, List<Ingredient> ingredients,
            String preparation, MealNutrients nutrients
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Ingredient(String foodId, String label, Double quantity, String unit) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Metadata(
            String provider, String model, String engineVersion, String rulesVersion,
            String promptVersion, String knowledgeVersion, String catalogVersion, Instant generatedAt,
            NutritionRequest.DataMode dataMode
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MealNutrients(
            String compositionVersion, String status, Integer documentedIngredients,
            Integer totalIngredients, Double coverageFraction, NutrientAmounts totals,
            List<CompositionEvidence> sources, List<UncoveredIngredient> uncovered
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record NutrientAmounts(
            Double energyKcal, Double proteinG, Double fatG,
            Double carbohydrateG, Double fiberG, Double sodiumMg
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record CompositionEvidence(
            String sourceId, String foodId, Integer fdcId, String sourceLabel,
            String form, Double gramsUsed, MassConversion conversion
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MassConversion(
            String unit, Double referenceQuantity, Double referenceGrams,
            Integer fdcPortionId, String description
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record UncoveredIngredient(String foodId, String reason) {}
}
