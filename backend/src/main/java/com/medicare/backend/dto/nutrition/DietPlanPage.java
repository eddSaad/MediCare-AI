package com.medicare.backend.dto.nutrition;

import java.util.List;

public record DietPlanPage(List<DietPlanSummary> items, int page, int size, long totalItems, int totalPages) {}
