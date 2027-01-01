package com.medicare.backend.service;

import com.medicare.backend.dto.nutrition.DietPlanResponse;
import com.medicare.backend.dto.nutrition.GeneratePlanRequest;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.nutrition.NutritionClient;
import com.medicare.backend.nutrition.NutritionResponse.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NutritionPlanService {

    private final NutritionPlanStore store;
    private final ObjectProvider<NutritionClient> nutritionClient;

    public DietPlanResponse generate(GeneratePlanRequest request) {
        var nutritionRequest = store.buildRequest(request);
        var client = nutritionClient.getIfAvailable();
        if (client == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "nutrition_unavailable",
                    "Nutrition plan generation is disabled.");
        }

        // The database transactions end before the HTTP request and resume only for revalidation or saving.
        var result = client.recommend(nutritionRequest);
        if (result.status() == Status.VALID) {
            return store.save(request, result);
        }
        store.verifyGeneration(request);
        return DietPlanResponse.from(null, result);
    }
}
