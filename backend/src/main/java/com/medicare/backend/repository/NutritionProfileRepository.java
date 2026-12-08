package com.medicare.backend.repository;

import com.medicare.backend.entity.NutritionProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface NutritionProfileRepository extends JpaRepository<NutritionProfile, Long> {

    Optional<NutritionProfile> findByUserId(Long userId);

    @Query("select p.revision from NutritionProfile p where p.user.id = :userId")
    Optional<Long> findRevisionByUserId(@Param("userId") Long userId);
}
