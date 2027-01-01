package com.medicare.backend.repository;

import com.medicare.backend.entity.DietPlan;
import com.medicare.backend.nutrition.NutritionRequest.PlanType;
import com.medicare.backend.nutrition.NutritionResponse.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface DietPlanRepository extends JpaRepository<DietPlan, Long> {

    interface Summary {
        Long getId();
        Long getAssessmentId();
        PlanType getPlanType();
        Status getStatus();
        long getProfileVersion();
        Instant getCreatedAt();
        String getResultData();
    }

    Page<Summary> findAllByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    Optional<DietPlan> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("delete from DietPlan p where p.id = :id and p.user.id = :userId")
    int deleteOwned(@Param("id") Long id, @Param("userId") Long userId);
}
