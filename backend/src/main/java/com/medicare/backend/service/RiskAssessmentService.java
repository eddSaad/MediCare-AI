package com.medicare.backend.service;

import com.medicare.backend.dto.assessment.AssessmentPrefillResponse;
import com.medicare.backend.dto.assessment.AssessmentRequest;
import com.medicare.backend.dto.assessment.AssessmentResponse;

import java.util.List;

public interface RiskAssessmentService {

    /** Form values from the profile, the latest health record and the latest lab tests. */
    AssessmentPrefillResponse getPrefill();

    /** Saves a health record, asks the model service for a prediction and stores the result. */
    AssessmentResponse assess(AssessmentRequest request);

    /** The user's assessments, newest first. */
    List<AssessmentResponse> getMyAssessments();

    AssessmentResponse getMyAssessment(Long id);
}
