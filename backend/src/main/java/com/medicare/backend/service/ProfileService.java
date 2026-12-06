package com.medicare.backend.service;

import com.medicare.backend.dto.profile.ProfileRequest;
import com.medicare.backend.dto.profile.ProfileResponse;

public interface ProfileService {

    ProfileResponse getMyProfile();

    ProfileResponse updateMyProfile(ProfileRequest request);
}
