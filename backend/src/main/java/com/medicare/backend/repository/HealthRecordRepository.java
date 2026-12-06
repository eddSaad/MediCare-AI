package com.medicare.backend.repository;

import com.medicare.backend.entity.HealthRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HealthRecordRepository extends JpaRepository<HealthRecord, Long> {

    List<HealthRecord> findByUserIdOrderByRecordedAtDesc(Long userId);

    Optional<HealthRecord> findFirstByUserIdOrderByRecordedAtDesc(Long userId);

    Optional<HealthRecord> findByIdAndUserId(Long id, Long userId);
}
