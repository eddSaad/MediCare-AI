package com.medicare.backend.prediction;

import com.medicare.backend.entity.HealthRecord;

/** Converts a health record into the contract's request: enums become lower-case values, booleans yes/no. */
public final class PredictionMapper {

    private PredictionMapper() {
    }

    public static PredictionRequest toRequest(HealthRecord record) {
        return new PredictionRequest(
                record.getAge(),
                code(record.getGender()),
                code(record.getEducationLevel()),
                record.getHeightCm(),
                record.getWeightKg(),
                record.getWaistCm(),
                record.getHipCm(),
                yesNo(record.getToldHighBloodPressure()),
                yesNo(record.getToldHighCholesterol()),
                yesNo(record.getTakingCholesterolMedication()),
                record.getSleepHours(),
                yesNo(record.getEverSmoked()),
                code(record.getCurrentSmoking()),
                record.getVigorousActivityFrequency(),
                code(record.getVigorousActivityUnit()),
                record.getVigorousActivityMinutes(),
                record.getHba1c(),
                record.getFastingGlucose()
        );
    }

    // UNIVERSITY_DEGREE -> "university_degree"
    private static String code(Enum<?> value) {
        return value == null ? null : value.name().toLowerCase();
    }

    private static String yesNo(Boolean value) {
        return value == null ? null : (value ? "yes" : "no");
    }
}
