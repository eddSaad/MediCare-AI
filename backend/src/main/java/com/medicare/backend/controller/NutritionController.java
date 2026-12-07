package com.medicare.backend.controller;

import com.medicare.backend.dto.nutrition.NutritionDemoRequest;
import com.medicare.backend.dto.nutrition.NutritionDemoResponse;
import com.medicare.backend.service.NutritionDemoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/nutrition")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "nutrition", name = "enabled", havingValue = "true")
public class NutritionController {

    private final NutritionDemoService demoService;

    @PostMapping("/demo/recommend")
    public ResponseEntity<NutritionDemoResponse> recommendDemo(@Valid @RequestBody NutritionDemoRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(demoService.recommend(request));
    }
}
