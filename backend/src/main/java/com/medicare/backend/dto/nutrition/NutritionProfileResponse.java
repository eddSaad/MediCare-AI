package com.medicare.backend.dto.nutrition;

import java.time.Instant;

public record NutritionProfileResponse(
        boolean configured,
        long version,
        Instant updatedAt,
        NutritionProfileData profile
) {}
