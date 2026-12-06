package com.fixforward.matching.repository;

import java.util.UUID;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.fixforward.matching.entity.MatchingResultEntity;

public interface MatchingResultRepository extends JpaRepository<MatchingResultEntity, UUID> {

    Optional<MatchingResultEntity> findByRepairRequestIdAndCustomerId(UUID repairRequestId, UUID customerId);

    /**
     * Atomic one-row-per-repair-request upsert. PostgreSQL serializes conflicting inserts
     * on the unique repair_request_id constraint, avoiding a read-then-insert race.
     */
    @Modifying
    @Query(value = """
            INSERT INTO matching_results
                (id, repair_request_id, customer_id, assessment_id, outcome, ranking_version, result_json, evaluated_at)
            VALUES
                (:id, :repairRequestId, :assessmentId, :outcome, :rankingVersion,
                 CAST(:resultJson AS jsonb), CURRENT_TIMESTAMP)
            ON CONFLICT (repair_request_id) DO UPDATE SET
                customer_id = EXCLUDED.customer_id,\n                assessment_id = EXCLUDED.assessment_id,
                outcome = EXCLUDED.outcome,
                ranking_version = EXCLUDED.ranking_version,
                result_json = EXCLUDED.result_json,
                evaluated_at = CURRENT_TIMESTAMP
            """, nativeQuery = true)
    int upsertEvaluation(
            @Param("id") UUID id,
            @Param("repairRequestId") UUID repairRequestId,
            @Param("assessmentId") UUID assessmentId,
            @Param("outcome") String outcome,
            @Param("rankingVersion") int rankingVersion,
            @Param("resultJson") String resultJson);
}
