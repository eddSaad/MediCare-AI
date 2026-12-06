package com.medicare.backend.entity.enums;

/** Lab tests a user can record. Each type carries its unit and accepted range. */
public enum LabTestType {
    HBA1C("%", 3.0, 20.0),
    FASTING_GLUCOSE("mg/dL", 40.0, 600.0);

    private final String unit;
    private final double min;
    private final double max;

    LabTestType(String unit, double min, double max) {
        this.unit = unit;
        this.min = min;
        this.max = max;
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
}
