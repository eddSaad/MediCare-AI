package com.medicare.backend.service;

import com.medicare.backend.dto.nutrition.NutritionDemoRequest;
import com.medicare.backend.dto.nutrition.NutritionDemoResponse;
import com.medicare.backend.entity.enums.Gender;
import com.medicare.backend.entity.enums.RiskLabel;
import com.medicare.backend.nutrition.NutritionClient;
import com.medicare.backend.nutrition.NutritionRequest;
import com.medicare.backend.nutrition.NutritionRequest.Answer;
import com.medicare.backend.nutrition.NutritionRequest.PlanType;
import com.medicare.backend.nutrition.NutritionResponse;
import com.medicare.backend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "nutrition", name = "enabled", havingValue = "true")
public class NutritionDemoService {

    private final CurrentUser currentUser;
    private final RiskAssessmentService assessments;
    private final NutritionClient client;

    public NutritionDemoResponse recommend(NutritionDemoRequest input) {
        currentUser.get();
        // Reuse the authenticated owner lookup. Its result stays inside Spring.
        assessments.getMyAssessment(input.assessmentId());
        return NutritionDemoResponse.from(recommendFixture(input.planType()));
    }

    // Fictional patient, for this demo endpoint and the tests only. Saved plans use the real profile.
    private NutritionResponse recommendFixture(PlanType planType) {
        var patient = new NutritionRequest.Patient(42, Gender.MALE, 175.0, 85.0, 27.76, null, null);
        var assessment = new NutritionRequest.Assessment(
                NutritionRequest.AssessmentSource.SYNTHETIC, false, RiskLabel.MEDIUM, 0.64,
                "fixture", "demo-v1", Instant.now()
        );
        var screening = new NutritionRequest.Screening(
                Answer.NO, Answer.NO, Answer.NO, Answer.NO, Answer.NO, Answer.NO, Answer.NO
        );
        var profile = new NutritionRequest.Profile(
                List.of(NutritionRequest.Objective.BALANCED, NutritionRequest.Objective.PREVENTION),
                NutritionRequest.AllergyStatus.DECLARED, List.of("PEANUT"), List.of("HALAL"), List.of(),
                NutritionRequest.BudgetLevel.LOW, null, "moroccan", 30, 3, screening
        );
        var request = new NutritionRequest(
                "1.0", UUID.randomUUID().toString(), NutritionRequest.DataMode.SYNTHETIC,
                "fr", planType, patient, assessment, profile
        );
        return client.recommend(request);
    }
}
