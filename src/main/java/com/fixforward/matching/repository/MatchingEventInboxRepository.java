package com.fixforward.matching.repository;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.fixforward.matching.entity.MatchingEventInboxEntity;

public interface MatchingEventInboxRepository
        extends JpaRepository<MatchingEventInboxEntity, UUID> {

    /** Insert the event marker once; concurrent duplicate deliveries become a no-op. */
    @Modifying
    @Query(value = """
            INSERT INTO matching_event_inbox
                (event_id, event_type, schema_version, occurred_at, repair_request_id,
                 assessment_id, processing_status, snapshot_json, received_at, validated_at)
            VALUES
                (:eventId, :eventType, :schemaVersion, :occurredAt, :repairRequestId,
                 :assessmentId, :processingStatus, CAST(:snapshotJson AS jsonb), :receivedAt, :validatedAt)
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("eventType") String eventType,
            @Param("schemaVersion") int schemaVersion,
            @Param("occurredAt") Instant occurredAt,
            @Param("repairRequestId") UUID repairRequestId,
            @Param("assessmentId") UUID assessmentId,
            @Param("processingStatus") String processingStatus,
            @Param("snapshotJson") String snapshotJson,
            @Param("receivedAt") Instant receivedAt,
            @Param("validatedAt") Instant validatedAt);
}
