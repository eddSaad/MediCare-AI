package com.medicare.backend.prediction;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Body sent to the model service, exactly as defined by the prediction contract.
 * Null fields are omitted: the contract rejects conditional fields that are present when they should not be.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PredictionRequest(
        @JsonProperty("age") Integer age,
        @JsonProperty("gender") String gender,
        @JsonProperty("education_level") String educationLevel,
        @JsonProperty("height_cm") Double heightCm,
        @JsonProperty("weight_kg") Double weightKg,
        @JsonProperty("waist_cm") Double waistCm,
        @JsonProperty("hip_cm") Double hipCm,
        @JsonProperty("told_high_blood_pressure") String toldHighBloodPressure,
        @JsonProperty("told_high_cholesterol") String toldHighCholesterol,
        @JsonProperty("taking_cholesterol_medication") String takingCholesterolMedication,
        @JsonProperty("sleep_hours") Double sleepHours,
        @JsonProperty("ever_smoked") String everSmoked,
        @JsonProperty("current_smoking") String currentSmoking,
        @JsonProperty("vigorous_activity_frequency") Integer vigorousActivityFrequency,
        @JsonProperty("vigorous_activity_unit") String vigorousActivityUnit,
        @JsonProperty("vigorous_activity_minutes") Double vigorousActivityMinutes,
        @JsonProperty("hba1c") Double hba1c,
        @JsonProperty("fasting_glucose") Double fastingGlucose
) {
}
