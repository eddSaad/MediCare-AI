package com.medicare.backend.dto.nutrition;

import com.medicare.backend.nutrition.NutritionRequest.PlanType;
import com.medicare.backend.nutrition.NutritionResponse;
import com.medicare.backend.nutrition.NutritionResponse.Status;

import java.util.List;

public record NutritionDemoResponse(
        boolean syntheticDemo,
        // false for the fictional patient, whose plan ignores the allergies of the user
        boolean profileUsed,
        boolean saved,
        String requestId,
        PlanType planType,
        Status status,
        String provider,
        List<String> recommendations,
        List<String> warnings,
        List<String> sourceIds,
        List<String> reasonCodes,
        String message,
        List<Day> days
) {
    public record Day(int day, List<Meal> meals) {}

    public record Meal(String slot, String title, List<Ingredient> ingredients, String preparation) {}

    public record Ingredient(String foodId, String label, double quantity, String unit) {}

    public static NutritionDemoResponse from(NutritionResponse response) {
        return from(response, false);
    }

    public static NutritionDemoResponse from(NutritionResponse response, boolean saved) {
        List<Day> days = response.days().stream()
                .map(day -> new Day(day.day(), day.meals().stream()
                        .map(NutritionDemoResponse::toMeal)
                        .toList()))
                .toList();
        return new NutritionDemoResponse(
                response.isDemo(), response.usesProfile(), saved, response.requestId(), response.planType(), response.status(),
                response.metadata().provider(), response.recommendations(), response.warnings(),
                response.sourceIds(), response.reasonCodes(), response.message(), days
        );
    }

    private static Meal toMeal(NutritionResponse.Meal meal) {
        List<Ingredient> ingredients = meal.ingredients().stream()
                .map(item -> new Ingredient(item.foodId(), item.label(), item.quantity(), item.unit()))
                .toList();
        return new Meal(meal.slot(), meal.title(), ingredients, meal.preparation());
    }
}
