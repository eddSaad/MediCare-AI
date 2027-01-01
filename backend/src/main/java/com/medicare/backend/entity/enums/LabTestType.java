package com.medicare.backend.entity.enums;

/**
 * Lab tests a user can record. Each type carries its unit, accepted range and the value from which
 * a result is in the diabetes range (ADA criteria) and must be checked by a doctor.
 */
public enum LabTestType {
    HBA1C("%", 3.0, 20.0, 6.5),
    FASTING_GLUCOSE("mg/dL", 40.0, 600.0, 126.0);

    private final String unit;
    private final double min;
    private final double max;
    private final double diabetesFrom;

    LabTestType(String unit, double min, double max, double diabetesFrom) {
        this.unit = unit;
        this.min = min;
        this.max = max;
        this.diabetesFrom = diabetesFrom;
    }

    public String unit() {
        return unit;
    }

    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    public boolean accepts(double value) {
        return value >= min && value <= max;
    }

    public boolean inDiabetesRange(Double value) {
        return value != null && value >= diabetesFrom;
    }
}
