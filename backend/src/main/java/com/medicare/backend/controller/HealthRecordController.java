package com.medicare.backend.controller;

import com.medicare.backend.dto.assessment.HealthRecordResponse;
import com.medicare.backend.service.HealthRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Read-only: records are created by assessments. */
@RestController
@RequestMapping("/api/health-records")
@RequiredArgsConstructor
public class HealthRecordController {

    private final HealthRecordService healthRecordService;

    @GetMapping
    public List<HealthRecordResponse> getRecords() {
        return healthRecordService.getMyRecords();
    }

    @GetMapping("/{id}")
    public HealthRecordResponse getRecord(@PathVariable Long id) {
        return healthRecordService.getMyRecord(id);
    }
}
