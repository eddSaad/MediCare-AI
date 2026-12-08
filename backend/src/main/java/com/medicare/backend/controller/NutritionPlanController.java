package com.medicare.backend.controller;

import com.medicare.backend.dto.nutrition.DietPlanPage;
import com.medicare.backend.dto.nutrition.DietPlanResponse;
import com.medicare.backend.dto.nutrition.GeneratePlanRequest;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.service.NutritionPlanService;
import com.medicare.backend.service.NutritionPlanStore;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/nutrition/plans")
@RequiredArgsConstructor
public class NutritionPlanController {

    private final NutritionPlanService service;
    private final NutritionPlanStore store;

    @PostMapping
    public ResponseEntity<DietPlanResponse> create(@Valid @RequestBody GeneratePlanRequest request) {
        var response = service.generate(request);
        var result = response.plan() == null ? ResponseEntity.ok()
                : ResponseEntity.created(URI.create("/api/nutrition/plans/" + response.plan().id()));
        return result.cacheControl(CacheControl.noStore()).body(response);
    }

    @GetMapping
    public ResponseEntity<DietPlanPage> list(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw ApiException.badRequest("invalid_parameter", "Use a nonnegative page and a page size from 1 to 100.");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(store.list(page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DietPlanResponse> get(@PathVariable long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(store.get(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        store.delete(id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
