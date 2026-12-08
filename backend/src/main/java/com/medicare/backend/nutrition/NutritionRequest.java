package com.medicare.backend.nutrition;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.medicare.backend.entity.enums.Gender;
import com.medicare.backend.entity.enums.RiskLabel;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.List;

/** Internal v1 request sent by Spring to the Nutrition service. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NutritionRequest(
        String schemaVersion,
        String requestId,
        DataMode dataMode,
        String language,
        PlanType planType,
        Patient patient,
        Assessment assessment,
        Profile nutritionProfile
) {
    public enum DataMode {
        @JsonProperty("synthetic") SYNTHETIC,
        @JsonProperty("real") REAL
    }

    public enum PlanType {
        @JsonProperty("advice") ADVICE,
        @JsonProperty("daily") DAILY,
        @JsonProperty("weekly") WEEKLY
    }

    public enum AssessmentSource {
        @JsonProperty("synthetic") SYNTHETIC,
        @JsonProperty("static") STATIC,
        @JsonProperty("remote") REMOTE
    }

    public enum Answer {
        @JsonProperty("yes") YES,
        @JsonProperty("no") NO,
        @JsonProperty("unknown") UNKNOWN
    }

    public enum AllergyStatus { NONE, DECLARED, UNKNOWN }

    public enum BudgetLevel { LOW, MEDIUM, HIGH, UNSPECIFIED }

    public enum Objective {
        BALANCED, PREVENTION, WEIGHT_MAINTENANCE, WEIGHT_LOSS,
        GLYCEMIC_SUPPORT, CARDIOVASCULAR_SUPPORT
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Patient(
            Integer age, Gender gender, Double heightCm, Double weightKg, Double bmi,
            Double hba1cPercent, Double fastingGlucoseMgDl
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Assessment(
            AssessmentSource source, Boolean preview, RiskLabel riskLabel, Double probability,
            String modelName, String modelVersion,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Instant assessedAt
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Profile(
            List<Objective> objectives, AllergyStatus allergyStatus, List<String> allergies,
            List<String> dietaryRestrictions, List<String> dislikedFoods, BudgetLevel budgetLevel,
            Double budgetMad, String cuisine, Integer cookingTimeMinutes, Integer mealsPerDay,
            Screening screening
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Screening(
            Answer diagnosedDiabetes, Answer pregnancy, Answer kidneyDisease, Answer eatingDisorder,
            Answer hypoglycemiaRiskMedication, Answer concerningSymptoms, Answer otherMedicalCondition
    ) {}
}
