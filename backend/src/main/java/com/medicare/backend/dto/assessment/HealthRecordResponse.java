package com.medicare.backend.dto.assessment;

import com.medicare.backend.entity.HealthRecord;
import com.medicare.backend.entity.enums.ActivityUnit;
import com.medicare.backend.entity.enums.CurrentSmoking;
import com.medicare.backend.entity.enums.EducationLevel;
import com.medicare.backend.entity.enums.Gender;

import java.time.Instant;

public record HealthRecordResponse(
        Long id,
        Instant recordedAt,
        Integer age,
        Gender gender,
        EducationLevel educationLevel,
        Double heightCm,
        Double weightKg,
        Double waistCm,
        Double hipCm,
        Double bmi,
        Double waistToHipRatio,
        Boolean toldHighBloodPressure,
        Boolean toldHighCholesterol,
        Boolean takingCholesterolMedication,
        Double sleepHours,
        Boolean everSmoked,
        CurrentSmoking currentSmoking,
        Integer vigorousActivityFrequency,
        ActivityUnit vigorousActivityUnit,
        Double vigorousActivityMinutes,
        Double hba1c,
        Double fastingGlucose
) {

    public static HealthRecordResponse from(HealthRecord r) {
        return new HealthRecordResponse(
                r.getId(), r.getRecordedAt(),
                r.getAge(), r.getGender(), r.getEducationLevel(),
                r.getHeightCm(), r.getWeightKg(), r.getWaistCm(), r.getHipCm(),
                r.getBmi(), r.getWaistToHipRatio(),
                r.getToldHighBloodPressure(), r.getToldHighCholesterol(), r.getTakingCholesterolMedication(),
                r.getSleepHours(), r.getEverSmoked(), r.getCurrentSmoking(),
                r.getVigorousActivityFrequency(), r.getVigorousActivityUnit(), r.getVigorousActivityMinutes(),
                r.getHba1c(), r.getFastingGlucose()
        );
    }
}
