package com.medicare.backend.service;

import com.medicare.backend.dto.assessment.HealthRecordResponse;

import java.util.List;

public interface HealthRecordService {

    /** The user's records, newest first. */
    List<HealthRecordResponse> getMyRecords();

    HealthRecordResponse getMyRecord(Long id);
}
