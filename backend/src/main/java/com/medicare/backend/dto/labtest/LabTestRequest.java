package com.medicare.backend.dto.labtest;

import com.medicare.backend.entity.enums.LabTestType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** The value range depends on the type and is checked in the service. */
public record LabTestRequest(
        @NotNull LabTestType type,
        @NotNull Double value,
        @NotNull @PastOrPresent LocalDate takenOn,
        @Size(max = 255) String note
) {
}
