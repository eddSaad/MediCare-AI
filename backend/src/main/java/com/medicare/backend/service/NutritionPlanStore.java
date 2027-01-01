package com.medicare.backend.service;

import com.medicare.backend.dto.nutrition.DietPlanPage;
import com.medicare.backend.dto.nutrition.DietPlanResponse;
import com.medicare.backend.dto.nutrition.DietPlanSummary;
import com.medicare.backend.dto.nutrition.GeneratePlanRequest;
import com.medicare.backend.dto.nutrition.NutritionProfileData;
import com.medicare.backend.entity.DietPlan;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.nutrition.NutritionRequest;
import com.medicare.backend.nutrition.NutritionRequestMapper;
import com.medicare.backend.nutrition.NutritionResponse;
import com.medicare.backend.repository.DietPlanRepository;
import com.medicare.backend.repository.NutritionProfileRepository;
import com.medicare.backend.repository.RiskAssessmentRepository;
import com.medicare.backend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class NutritionPlanStore {

    private final CurrentUser currentUser;
    private final DietPlanRepository plans;
    private final NutritionProfileRepository profiles;
    private final RiskAssessmentRepository assessments;
    private final JsonMapper jsonMapper;

    /** Request built only from data owned by the signed-in user. */
    @Transactional(readOnly = true)
    public NutritionRequest buildRequest(GeneratePlanRequest request) {
        long owner = currentUser.get().getId();
        verifyContext(owner, request);
        var assessment = assessments.findByIdAndUserId(request.assessmentId(), owner)
                .orElseThrow(() -> ApiException.notFound("Assessment not found"));
        var profile = profiles.findByUserId(owner)
                .map(saved -> jsonMapper.readValue(saved.getProfileData(), NutritionProfileData.class))
                .orElseThrow(() -> ApiException.conflict(
                        "nutrition_profile_required", "Configure your nutrition profile first."));
        return NutritionRequestMapper.toRequest(request.planType(), assessment, profile);
    }

    @Transactional(readOnly = true)
    public void verifyGeneration(GeneratePlanRequest request) {
        verifyContext(currentUser.get().getId(), request);
    }

    @Transactional
    public DietPlanResponse save(GeneratePlanRequest request, NutritionResponse result) {
        var owner = currentUser.getForUpdate();
        verifyContext(owner.getId(), request);
        var assessment = assessments.getReferenceById(request.assessmentId());
        var plan = plans.saveAndFlush(new DietPlan(owner, assessment, result.planType(),
                request.profileVersion(), jsonMapper.writeValueAsString(result)));
        return DietPlanResponse.from(summary(plan, request.profileVersion(), result), result);
    }

    @Transactional(readOnly = true)
    public DietPlanPage list(int page, int size) {
        long owner = currentUser.get().getId();
        long currentVersion = profileVersion(owner);
        var result = plans.findAllByUserIdOrderByCreatedAtDescIdDesc(owner, PageRequest.of(page, size));
        var items = result.map(plan -> new DietPlanSummary(
                plan.getId(), plan.getAssessmentId(), plan.getPlanType(), plan.getStatus(),
                plan.getProfileVersion(), plan.getProfileVersion() != currentVersion,
                jsonMapper.readValue(plan.getResultData(), NutritionResponse.class).isDemo(), plan.getCreatedAt()
        ));
        return new DietPlanPage(items.getContent(), items.getNumber(), items.getSize(),
                items.getTotalElements(), items.getTotalPages());
    }

    @Transactional(readOnly = true)
    public DietPlanResponse get(long id) {
        long owner = currentUser.get().getId();
        var plan = plans.findByIdAndUserId(id, owner)
                .orElseThrow(() -> ApiException.notFound("Nutrition plan not found"));
        var result = jsonMapper.readValue(plan.getResultData(), NutritionResponse.class);
        return DietPlanResponse.from(summary(plan, profileVersion(owner), result), result);
    }

    @Transactional
    public void delete(long id) {
        if (plans.deleteOwned(id, currentUser.get().getId()) == 0) {
            throw ApiException.notFound("Nutrition plan not found");
        }
    }

    private void verifyContext(long owner, GeneratePlanRequest request) {
        if (!assessments.existsByIdAndUserId(request.assessmentId(), owner)) {
            throw ApiException.notFound("Assessment not found");
        }
        long version = profileVersion(owner);
        if (version == 0) {
            throw ApiException.conflict("nutrition_profile_required", "Configure your nutrition profile first.");
        }
        if (version != request.profileVersion()) {
            throw ApiException.conflict("nutrition_profile_version_conflict",
                    "The nutrition profile has changed. Reload it before generating a plan.");
        }
    }

    private long profileVersion(long owner) {
        return profiles.findRevisionByUserId(owner).map(revision -> revision + 1).orElse(0L);
    }

    private DietPlanSummary summary(DietPlan plan, long currentVersion, NutritionResponse result) {
        return new DietPlanSummary(plan.getId(), plan.getAssessmentId(), plan.getPlanType(), plan.getStatus(),
                plan.getProfileVersion(), plan.getProfileVersion() != currentVersion,
                result.isDemo(), plan.getCreatedAt());
    }
}
