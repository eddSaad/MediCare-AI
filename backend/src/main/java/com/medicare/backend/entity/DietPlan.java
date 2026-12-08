package com.medicare.backend.entity;

import com.medicare.backend.nutrition.NutritionRequest.PlanType;
import com.medicare.backend.nutrition.NutritionResponse.Status;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "diet_plans", indexes = {
        @Index(name = "ix_diet_plans_user_created", columnList = "user_id, created_at DESC, id DESC"),
        @Index(name = "ix_diet_plans_assessment", columnList = "assessment_id")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DietPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_id", updatable = false)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private RiskAssessment assessment;

    @Column(name = "assessment_id", insertable = false, updatable = false)
    private Long assessmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private PlanType planType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private Status status;

    @Column(nullable = false, updatable = false)
    private long profileVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_data", nullable = false, updatable = false)
    private String resultData;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public DietPlan(User owner, RiskAssessment assessment, PlanType planType, long profileVersion, String resultData) {
        this.user = owner;
        this.assessment = assessment;
        this.assessmentId = assessment.getId();
        this.planType = planType;
        this.profileVersion = profileVersion;
        this.resultData = resultData;
        this.status = Status.VALID;
    }
}
