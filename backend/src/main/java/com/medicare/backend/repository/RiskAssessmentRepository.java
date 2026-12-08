package com.medicare.backend.repository;

import com.medicare.backend.entity.RiskAssessment;
import com.medicare.backend.entity.enums.RiskLabel;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RiskAssessmentRepository extends JpaRepository<RiskAssessment, Long> {

    // Health record is always displayed with the assessment, so load it in the same query
    @EntityGraph(attributePaths = "healthRecord")
    List<RiskAssessment> findByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = "healthRecord")
    Optional<RiskAssessment> findByIdAndUserId(Long id, Long userId);

    boolean existsByIdAndUserId(Long id, Long userId);

    long countByModelName(String modelName);

    long countByRiskLabelAndModelNameNot(RiskLabel riskLabel, String modelName);

    /** Number of assessments and last assessment date, per user. */
    @Query("""
            select a.user.id as userId, count(a) as count, max(a.createdAt) as lastAt
            from RiskAssessment a
            where a.user.id in :userIds
            group by a.user.id
            """)
    List<UserActivity> findActivity(Collection<Long> userIds);

    interface UserActivity {
        Long getUserId();

        long getCount();

        Instant getLastAt();
    }
}
