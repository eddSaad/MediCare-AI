package com.medicare.backend.service.impl;

import com.medicare.backend.dto.assessment.HealthRecordResponse;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.repository.HealthRecordRepository;
import com.medicare.backend.security.CurrentUser;
import com.medicare.backend.service.HealthRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HealthRecordServiceImpl implements HealthRecordService {

    private final CurrentUser currentUser;
    private final HealthRecordRepository healthRecordRepository;

    @Override
    public List<HealthRecordResponse> getMyRecords() {
        return healthRecordRepository.findByUserIdOrderByRecordedAtDesc(currentUser.id()).stream()
                .map(HealthRecordResponse::from)
                .toList();
    }

    @Override
    public HealthRecordResponse getMyRecord(Long id) {
        return healthRecordRepository.findByIdAndUserId(id, currentUser.id())
                .map(HealthRecordResponse::from)
                .orElseThrow(() -> ApiException.notFound("Health record not found"));
    }
}
