package com.medicare.backend.service;

import com.medicare.backend.dto.labtest.LabTestRequest;
import com.medicare.backend.dto.labtest.LabTestResponse;

import java.util.List;

public interface LabTestService {

    /** The user's lab tests, most recent sample first. */
    List<LabTestResponse> getMyLabTests();

    LabTestResponse create(LabTestRequest request);

    LabTestResponse update(Long id, LabTestRequest request);

    void delete(Long id);
}
