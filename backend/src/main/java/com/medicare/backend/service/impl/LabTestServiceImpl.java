package com.medicare.backend.service.impl;

import com.medicare.backend.dto.labtest.LabTestRequest;
import com.medicare.backend.dto.labtest.LabTestResponse;
import com.medicare.backend.entity.LabTest;
import com.medicare.backend.entity.enums.LabTestType;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.exception.ValidationException;
import com.medicare.backend.repository.LabTestRepository;
import com.medicare.backend.security.CurrentUser;
import com.medicare.backend.service.LabTestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LabTestServiceImpl implements LabTestService {

    private final CurrentUser currentUser;
    private final LabTestRepository labTestRepository;

    @Override
    @Transactional(readOnly = true)
    public List<LabTestResponse> getMyLabTests() {
        return labTestRepository.findByUserIdOrderByTakenOnDescCreatedAtDesc(currentUser.id()).stream()
                .map(LabTestResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public LabTestResponse create(LabTestRequest request) {
        LabTest test = new LabTest();
        test.setUser(currentUser.get());
        apply(test, request);
        return LabTestResponse.from(labTestRepository.save(test));
    }

    @Override
    @Transactional
    public LabTestResponse update(Long id, LabTestRequest request) {
        LabTest test = findMine(id);
        apply(test, request);
        return LabTestResponse.from(test);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        labTestRepository.delete(findMine(id));
    }

    private void apply(LabTest test, LabTestRequest request) {
        LabTestType type = request.type();
        if (!type.accepts(request.value())) {
            throw ValidationException.of("value", "range",
                    "value must be between %s and %s %s".formatted(type.min(), type.max(), type.unit()));
        }
        test.setType(type);
        test.setValue(request.value());
        test.setTakenOn(request.takenOn());
        test.setNote(request.note() == null || request.note().isBlank() ? null : request.note().trim());
    }

    private LabTest findMine(Long id) {
        return labTestRepository.findByIdAndUserId(id, currentUser.id())
                .orElseThrow(() -> ApiException.notFound("Lab test not found"));
    }
}
