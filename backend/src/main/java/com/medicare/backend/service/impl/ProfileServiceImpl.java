package com.medicare.backend.service.impl;

import com.medicare.backend.dto.profile.ProfileRequest;
import com.medicare.backend.dto.profile.ProfileResponse;
import com.medicare.backend.entity.UserProfile;
import com.medicare.backend.repository.UserProfileRepository;
import com.medicare.backend.security.CurrentUser;
import com.medicare.backend.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileServiceImpl implements ProfileService {

    private final CurrentUser currentUser;
    private final UserProfileRepository profileRepository;

    @Override
    @Transactional(readOnly = true)
    public ProfileResponse getMyProfile() {
        return ProfileResponse.from(findMyProfile());
    }

    @Override
    @Transactional
    public ProfileResponse updateMyProfile(ProfileRequest request) {
        UserProfile profile = findMyProfile();
        profile.setFirstName(trimToNull(request.firstName()));
        profile.setLastName(trimToNull(request.lastName()));
        profile.setBirthDate(request.birthDate());
        profile.setGender(request.gender());
        profile.setEducationLevel(request.educationLevel());
        profile.setPhone(trimToNull(request.phone()));
        profile.setCity(trimToNull(request.city()));
        return ProfileResponse.from(profile);
    }

    // Profile is created at registration; it is recreated here if it was ever missing
    private UserProfile findMyProfile() {
        return profileRepository.findByUserId(currentUser.id())
                .orElseGet(() -> profileRepository.save(new UserProfile(currentUser.get())));
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
