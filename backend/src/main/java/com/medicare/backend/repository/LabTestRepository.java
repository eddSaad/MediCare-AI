package com.medicare.backend.repository;

import com.medicare.backend.entity.LabTest;
import com.medicare.backend.entity.enums.LabTestType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LabTestRepository extends JpaRepository<LabTest, Long> {

    List<LabTest> findByUserIdOrderByTakenOnDescCreatedAtDesc(Long userId);

    Optional<LabTest> findFirstByUserIdAndTypeOrderByTakenOnDescCreatedAtDesc(Long userId, LabTestType type);

    Optional<LabTest> findByIdAndUserId(Long id, Long userId);
}
