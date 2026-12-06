package com.fixforward.matching.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.fixforward.matching.entity.MatchingResultEntity;

public interface MatchingResultRepository extends JpaRepository<MatchingResultEntity, UUID> {
    Optional<MatchingResultEntity> findByRepairRequestId(UUID repairRequestId);
}