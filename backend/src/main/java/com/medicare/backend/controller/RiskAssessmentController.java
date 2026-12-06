package com.medicare.backend.controller;

import com.medicare.backend.dto.assessment.AssessmentPrefillResponse;
import com.medicare.backend.dto.assessment.AssessmentRequest;
import com.medicare.backend.dto.assessment.AssessmentResponse;
import com.medicare.backend.service.RiskAssessmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/assessments")
@RequiredArgsConstructor
public class RiskAssessmentController {

    private final RiskAssessmentService assessmentService;

    // Values to prefill the form before a new assessment
    @GetMapping("/prefill")
    public AssessmentPrefillResponse getPrefill() {
        return assessmentService.getPrefill();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AssessmentResponse assess(@Valid @RequestBody AssessmentRequest request) {
        return assessmentService.assess(request);
    }

    @GetMapping
    public List<AssessmentResponse> getAssessments() {
        return assessmentService.getMyAssessments();
    }

    @GetMapping("/{id}")
    public AssessmentResponse getAssessment(@PathVariable Long id) {
        return assessmentService.getMyAssessment(id);
    }
}
