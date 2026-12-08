package com.medicare.backend.dto.nutrition;

import com.medicare.backend.nutrition.NutritionRequest.AllergyStatus;
import com.medicare.backend.nutrition.NutritionRequest.Answer;
import com.medicare.backend.nutrition.NutritionRequest.BudgetLevel;
import com.medicare.backend.nutrition.NutritionRequest.Objective;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record NutritionProfileData(
        @NotNull @Size(min = 1, max = 6) List<@NotNull Objective> objectives,
        @NotNull AllergyStatus allergyStatus,
        @NotNull @Size(max = 30) List<@NotNull @Pattern(regexp = CODE) String> allergies,
        @NotNull @Size(max = 30) List<@NotNull @Pattern(regexp = CODE) String> dietaryRestrictions,
        @NotNull @Size(max = 30) List<@NotNull @Pattern(regexp = CODE) String> dislikedFoods,
        @NotNull BudgetLevel budgetLevel,
        @DecimalMin(value = "0", inclusive = false) @Digits(integer = 8, fraction = 2) BigDecimal budgetMad,
        @Pattern(regexp = CODE) String cuisine,
        @Min(0) @Max(180) Integer cookingTimeMinutes,
        @NotNull @Min(3) @Max(4) Integer mealsPerDay,
        @NotNull @Valid Screening screening,
        @Pattern(regexp = "fr") String language
) {
    private static final String CODE = "^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$";

    public NutritionProfileData {
        language = language == null ? "fr" : language;
    }

    public record Screening(
            @NotNull Answer diagnosedDiabetes,
            @NotNull Answer pregnancy,
            @NotNull Answer kidneyDisease,
            @NotNull Answer eatingDisorder,
            @NotNull Answer hypoglycemiaRiskMedication,
            @NotNull Answer concerningSymptoms,
            @NotNull Answer otherMedicalCondition
    ) {}
}
