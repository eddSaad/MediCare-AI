package com.medicare.backend.dto.assessment;

import com.medicare.backend.entity.enums.ActivityUnit;
import com.medicare.backend.entity.enums.CurrentSmoking;
import com.medicare.backend.entity.enums.EducationLevel;
import com.medicare.backend.entity.enums.Gender;
import jakarta.validation.constraints.*;

/**
 * The 18 inputs of the prediction contract.
 * Ranges are the platform's (at least as strict as the contract).
 * Conditional rules (smoking, activity) are checked in the service.
 */
public record AssessmentRequest(
        // Personal
        @NotNull @Min(18) @Max(80) Integer age,
        @NotNull Gender gender,
        @NotNull EducationLevel educationLevel,

        // Body measurements
        @NotNull @DecimalMin("100") @DecimalMax("250") Double heightCm,
        @NotNull @DecimalMin("30") @DecimalMax("300") Double weightKg,
        @NotNull @DecimalMin("40") @DecimalMax("200") Double waistCm,
        @NotNull @DecimalMin("50") @DecimalMax("200") Double hipCm,

        // Medical history
        @NotNull Boolean toldHighBloodPressure,
        @NotNull Boolean toldHighCholesterol,
        @NotNull Boolean takingCholesterolMedication,

        // Lifestyle
        @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("24") Double sleepHours,
        @NotNull Boolean everSmoked,
        CurrentSmoking currentSmoking,
        @NotNull @Min(0) @Max(100) Integer vigorousActivityFrequency,
        ActivityUnit vigorousActivityUnit,
        @DecimalMin("1") @DecimalMax("600") Double vigorousActivityMinutes,

        // Clinical
        @NotNull @DecimalMin("3.0") @DecimalMax("20.0") Double hba1c,
        @NotNull @DecimalMin("40") @DecimalMax("600") Double fastingGlucose
) {
}
