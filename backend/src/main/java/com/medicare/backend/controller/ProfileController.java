package com.medicare.backend.controller;

import com.medicare.backend.dto.profile.ProfileRequest;
import com.medicare.backend.dto.profile.ProfileResponse;
import com.medicare.backend.service.ProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping
    public ProfileResponse getProfile() {
        return profileService.getMyProfile();
    }

    @PutMapping
    public ProfileResponse updateProfile(@Valid @RequestBody ProfileRequest request) {
        return profileService.updateMyProfile(request);
    }
}
