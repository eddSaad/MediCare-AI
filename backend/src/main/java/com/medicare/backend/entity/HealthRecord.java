package com.medicare.backend.entity;

import com.medicare.backend.entity.enums.ActivityUnit;
import com.medicare.backend.entity.enums.CurrentSmoking;
import com.medicare.backend.entity.enums.EducationLevel;
import com.medicare.backend.entity.enums.Gender;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/**
 * Dated snapshot of everything the user entered for one assessment.
 * The history of records is used for tracking and to prefill the next assessment.
 */
@Entity
@Table(name = "health_records")
@Getter
@Setter
@NoArgsConstructor
public class HealthRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    // Personal
    private Integer age;

    @Enumerated(EnumType.STRING)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    private EducationLevel educationLevel;

    // Body measurements (metric)
    private Double heightCm;
    private Double weightKg;
    private Double waistCm;
    private Double hipCm;

    // Medical history
    private Boolean toldHighBloodPressure;
    private Boolean toldHighCholesterol;
    private Boolean takingCholesterolMedication;

    // Lifestyle
    private Double sleepHours;
    private Boolean everSmoked;

    @Enumerated(EnumType.STRING)
    private CurrentSmoking currentSmoking;

    private Integer vigorousActivityFrequency;

    @Enumerated(EnumType.STRING)
    private ActivityUnit vigorousActivityUnit;

    private Double vigorousActivityMinutes;

    // Clinical
    private Double hba1c;
    private Double fastingGlucose;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant recordedAt;

    /** Body mass index (kg/m²), for display only: the model computes its own. */
    public Double getBmi() {
        if (heightCm == null || weightKg == null || heightCm <= 0) return null;
        double heightM = heightCm / 100;
        return weightKg / (heightM * heightM);
    }

    /** Waist-to-hip ratio, for display only. */
    public Double getWaistToHipRatio() {
        if (waistCm == null || hipCm == null || hipCm <= 0) return null;
        return waistCm / hipCm;
    }
}
