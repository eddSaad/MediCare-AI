package com.medicare.backend.dto.assessment;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Values to prefill the next assessment form, with where they come from.
 * Any value can be null when nothing is known yet.
 */
public record AssessmentPrefillResponse(
        AssessmentRequest values,
        // Date of the health record used, null for a first assessment
        Instant lastRecordAt,
        // Dates of the lab tests used for HbA1c and fasting glucose, null when taken from the record
        LocalDate hba1cTakenOn,
        LocalDate fastingGlucoseTakenOn
) {
}
