package com.medicare.backend.service;

import com.medicare.backend.dto.nutrition.NutritionProfileData;
import com.medicare.backend.dto.nutrition.NutritionProfileRequest;
import com.medicare.backend.dto.nutrition.NutritionProfileResponse;
import com.medicare.backend.entity.NutritionProfile;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.exception.ValidationException;
import com.medicare.backend.nutrition.NutritionRequest.AllergyStatus;
import com.medicare.backend.nutrition.NutritionRequest.Objective;
import com.medicare.backend.repository.NutritionProfileRepository;
import com.medicare.backend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashSet;

@Service
@RequiredArgsConstructor
public class NutritionProfileService {

    private final CurrentUser currentUser;
    private final NutritionProfileRepository profiles;
    private final JsonMapper jsonMapper;

    @Transactional(readOnly = true)
    public NutritionProfileResponse get() {
        return profiles.findByUserId(currentUser.get().getId())
                .map(this::toResponse)
                .orElseGet(() -> new NutritionProfileResponse(false, 0, null, null));
    }

    @Transactional
    public NutritionProfileResponse put(NutritionProfileRequest request) {
        // Lock the account, which exists even before the first profile write.
        var owner = currentUser.getForUpdate();
        var existing = profiles.findByUserId(owner.getId());
        long expectedVersion = existing.map(NutritionProfile::publicVersion).orElse(0L);
        if (expectedVersion != request.version()) {
            throw ApiException.conflict("nutrition_profile_version_conflict",
                    "The nutrition profile has changed. Reload it before saving.");
        }

        validate(request.profile());
        String profileData = jsonMapper.writeValueAsString(request.profile());
        if (existing.isEmpty()) {
            return toResponse(profiles.saveAndFlush(new NutritionProfile(owner, profileData)));
        }
        var profile = existing.get();
        profile.replaceProfileData(profileData);
        return toResponse(profiles.saveAndFlush(profile));
    }

    private NutritionProfileResponse toResponse(NutritionProfile saved) {
        var profile = jsonMapper.readValue(saved.getProfileData(), NutritionProfileData.class);
        return new NutritionProfileResponse(true, saved.publicVersion(), saved.getUpdatedAt(), profile);
    }

    private void validate(NutritionProfileData profile) {
        var objectives = new HashSet<>(profile.objectives());
        if (objectives.size() != profile.objectives().size()) {
            throw ValidationException.of("profile.objectives", "duplicate", "Choose each objective at most once.");
        }
        if (objectives.contains(Objective.WEIGHT_LOSS) && objectives.contains(Objective.WEIGHT_MAINTENANCE)) {
            throw ValidationException.of("profile.objectives", "incompatible_objectives",
                    "Choose either weight loss or weight maintenance.");
        }

        if (profile.allergyStatus() == AllergyStatus.DECLARED && profile.allergies().isEmpty()) {
            throw ValidationException.of("profile.allergies", "required_if_declared",
                    "Declare at least one allergy when allergy status is DECLARED.");
        }
        if (profile.allergyStatus() == AllergyStatus.NONE && !profile.allergies().isEmpty()) {
            throw ValidationException.of("profile.allergies", "incompatible_allergy_status",
                    "Allergy status NONE requires an empty allergy list.");
        }
    }
}
