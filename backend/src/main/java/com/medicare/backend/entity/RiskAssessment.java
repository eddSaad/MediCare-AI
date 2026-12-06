package com.medicare.backend.entity;

import com.medicare.backend.entity.enums.RiskLabel;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/** Result returned by the model service for one health record. */
@Entity
@Table(name = "risk_assessments")
@Getter
@Setter
@NoArgsConstructor
public class RiskAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    // The inputs used for this prediction
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "health_record_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private HealthRecord healthRecord;

    // Values returned by the model service
    @Column(nullable = false)
    private String predictionId;

    @Column(nullable = false)
    private String modelName;

    @Column(nullable = false)
    private String modelVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RiskLabel riskLabel;

    @Column(nullable = false)
    private Double probability;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
