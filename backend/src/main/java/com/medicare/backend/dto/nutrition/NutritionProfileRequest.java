package com.medicare.backend.dto.nutrition;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record NutritionProfileRequest(
        @NotNull @PositiveOrZero Long version,
        @NotNull @Valid NutritionProfileData profile
) {}
