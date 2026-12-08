package com.medicare.backend.controller;

import com.medicare.backend.dto.nutrition.NutritionProfileRequest;
import com.medicare.backend.dto.nutrition.NutritionProfileResponse;
import com.medicare.backend.service.NutritionProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/nutrition/profile")
@RequiredArgsConstructor
public class NutritionProfileController {

    private final NutritionProfileService profiles;

    @GetMapping
    public ResponseEntity<NutritionProfileResponse> get() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.get());
    }

    @PutMapping
    public ResponseEntity<NutritionProfileResponse> put(@Valid @RequestBody NutritionProfileRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.put(request));
    }
}
