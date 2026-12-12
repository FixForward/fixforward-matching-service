package com.fixforward.matching.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.fixforward.matching.entity.MatchingResultEntity;

public interface MatchingResultRepository extends JpaRepository<MatchingResultEntity, UUID> {

    Optional<MatchingResultEntity> findByRepairRequestId(UUID repairRequestId);

    Optional<MatchingResultEntity> findByRepairRequestIdAndCustomerId(UUID repairRequestId, UUID customerId);\n\n    java.util.List<MatchingResultEntity> findAllByOutcomeOrderByEvaluatedAtDesc(String outcome);

    /**
     * Atomic one-row-per-repair-request upsert. Ownership is replaced from the
     * authoritative Repair Request snapshot whenever a newer assessment is processed.
     */
    @Modifying
    @Query(value = """
            INSERT INTO matching_results
                (id, repair_request_id, customer_id, assessment_id, outcome, ranking_version, result_json, evaluated_at)
            VALUES
                (:id, :repairRequestId, :customerId, :assessmentId, :outcome, :rankingVersion,
                 CAST(:resultJson AS jsonb), CURRENT_TIMESTAMP)
            ON CONFLICT (repair_request_id) DO UPDATE SET
                customer_id = EXCLUDED.customer_id,
                assessment_id = EXCLUDED.assessment_id,
                outcome = EXCLUDED.outcome,
                ranking_version = EXCLUDED.ranking_version,
                result_json = EXCLUDED.result_json,
                evaluated_at = CURRENT_TIMESTAMP
            """, nativeQuery = true)
    int upsertEvaluation(
            @Param("id") UUID id,
            @Param("repairRequestId") UUID repairRequestId,
            @Param("customerId") UUID customerId,
            @Param("assessmentId") UUID assessmentId,
            @Param("outcome") String outcome,
            @Param("rankingVersion") int rankingVersion,
            @Param("resultJson") String resultJson);
}
