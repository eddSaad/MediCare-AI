package com.medicare.backend.dto.admin;

/** Figures shown at the top of the admin page. Risk counts exclude preview (static model) results. */
public record AdminStatsResponse(
        long totalUsers,
        long activeUsers,
        long disabledUsers,
        long admins,
        long totalAssessments,
        long previewAssessments,
        long lowRisk,
        long mediumRisk,
        long highRisk
) {
}
