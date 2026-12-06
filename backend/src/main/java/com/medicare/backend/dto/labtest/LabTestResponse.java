package com.medicare.backend.dto.labtest;

import com.medicare.backend.entity.LabTest;
import com.medicare.backend.entity.enums.LabTestType;

import java.time.LocalDate;

public record LabTestResponse(Long id, LabTestType type, String unit, Double value, LocalDate takenOn, String note) {

    public static LabTestResponse from(LabTest test) {
        return new LabTestResponse(test.getId(), test.getType(), test.getType().unit(), test.getValue(), test.getTakenOn(), test.getNote());
    }
}
