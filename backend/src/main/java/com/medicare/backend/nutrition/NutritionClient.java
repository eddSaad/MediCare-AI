package com.medicare.backend.nutrition;

import com.medicare.backend.exception.ApiException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@Component
@ConditionalOnProperty(prefix = "nutrition", name = "enabled", havingValue = "true")
public class NutritionClient {

    private static final String PATH = "/api/v1/nutrition/recommend";
    private static final Set<String> UNITS = Set.of("g", "ml", "portion");
    private static final Set<String> MAIN_SLOTS = Set.of("breakfast", "lunch", "dinner");
    private static final Set<String> ALL_SLOTS = Set.of("breakfast", "lunch", "dinner", "snack");

    private final RestClient restClient;

    public NutritionClient(NutritionProperties properties) {
        var httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(factory)
                .build();
    }

    public NutritionResponse recommend(NutritionRequest request) {
        if (!"1.0".equals(request.schemaVersion()) || request.requestId() == null
                || request.requestId().isBlank() || request.planType() == null
                || !"fr".equals(request.language())) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_CONTENT, "validation_error", "Invalid Nutrition request envelope."
            );
        }
        if (request.dataMode() != NutritionRequest.DataMode.SYNTHETIC
                || (request.assessment() != null
                && request.assessment().source() == NutritionRequest.AssessmentSource.REMOTE)) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_CONTENT, "validation_error",
                    "Nutrition currently accepts synthetic demo data only."
            );
        }

        NutritionResponse response;
        try {
            var reply = restClient.post().uri(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .toEntity(NutritionResponse.class);
            if (reply.getStatusCode().value() != 200) {
                throw invalidOutput();
            }
            response = reply.getBody();
        } catch (RestClientResponseException exception) {
            throw mapHttpError(exception.getStatusCode().value());
        } catch (RestClientException exception) {
            if (isTimeout(exception)) {
                throw timeout();
            }
            if (exception instanceof ResourceAccessException) {
                throw unavailable();
            }
            throw invalidOutput();
        }
        validateResponse(request, response);
        return response;
    }

    private void validateResponse(NutritionRequest request, NutritionResponse response) {
        if (response == null || response.status() == null || response.days() == null
                || response.metadata() == null || response.metadata().generatedAt() == null
                || response.metadata().provider() == null || response.metadata().provider().isBlank()
                || !Objects.equals(request.schemaVersion(), response.schemaVersion())
                || !Objects.equals(request.requestId(), response.requestId())
                || request.planType() != response.planType()
                || !Objects.equals(request.language(), response.language())) {
            throw invalidOutput();
        }

        switch (response.status()) {
            case VALID -> validatePlan(request, response);
            case GENERAL_ONLY -> {
                if (!response.days().isEmpty() || response.recommendations() == null
                        || response.recommendations().isEmpty()) {
                    throw invalidOutput();
                }
            }
            case REFERRED -> {
                if (!response.days().isEmpty() || response.recommendations() == null
                        || !response.recommendations().isEmpty() || response.reasonCodes() == null
                        || response.reasonCodes().isEmpty()) {
                    throw invalidOutput();
                }
            }
        }
    }

    private void validatePlan(NutritionRequest request, NutritionResponse response) {
        if (request.planType() == NutritionRequest.PlanType.ADVICE) {
            throw invalidOutput();
        }
        int expectedDays = request.planType() == NutritionRequest.PlanType.DAILY ? 1 : 7;
        int expectedMeals = request.nutritionProfile() == null
                || request.nutritionProfile().mealsPerDay() == null
                ? 3 : request.nutritionProfile().mealsPerDay();
        if (response.days().size() != expectedDays || expectedMeals < 3 || expectedMeals > 4) {
            throw invalidOutput();
        }

        Set<String> expectedSlots = expectedMeals == 4 ? ALL_SLOTS : MAIN_SLOTS;
        for (int index = 0; index < expectedDays; index++) {
            var day = response.days().get(index);
            if (day == null || !Objects.equals(day.day(), index + 1)
                    || day.meals() == null || day.meals().size() != expectedMeals) {
                throw invalidOutput();
            }
            Set<String> slots = new HashSet<>();
            for (var meal : day.meals()) {
                if (meal == null || meal.slot() == null
                        || meal.ingredients() == null || meal.ingredients().isEmpty()) {
                    throw invalidOutput();
                }
                slots.add(meal.slot());
                for (var ingredient : meal.ingredients()) {
                    if (ingredient == null || ingredient.foodId() == null || ingredient.foodId().isBlank()
                            || ingredient.quantity() == null || !Double.isFinite(ingredient.quantity())
                            || ingredient.quantity() <= 0 || ingredient.unit() == null
                            || !UNITS.contains(ingredient.unit())) {
                        throw invalidOutput();
                    }
                }
            }
            if (!expectedSlots.equals(slots)) {
                throw invalidOutput();
            }
        }
    }

    private ApiException mapHttpError(int status) {
        return switch (status) {
            case 422 -> new ApiException(
                    HttpStatus.UNPROCESSABLE_CONTENT, "validation_error",
                    "The Nutrition service rejected the request."
            );
            case 503 -> unavailable();
            case 504 -> timeout();
            default -> invalidOutput();
        };
    }

    private boolean isTimeout(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private ApiException unavailable() {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE, "nutrition_unavailable", "The Nutrition service is unavailable."
        );
    }

    private ApiException timeout() {
        return new ApiException(
                HttpStatus.GATEWAY_TIMEOUT, "nutrition_timeout", "The Nutrition request timed out."
        );
    }

    private ApiException invalidOutput() {
        return new ApiException(
                HttpStatus.BAD_GATEWAY, "nutrition_invalid_output", "The Nutrition response was invalid."
        );
    }
}
