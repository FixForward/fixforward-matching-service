package com.fixforward.matching.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Durable inbox for RepairRequestReadyForMatching deliveries.
 * A row is written only after the authoritative Repair Request snapshot
 * has been fetched and validated successfully.
 */
@Entity
@Table(name = "matching_event_inbox")
public class MatchingEventInboxEntity {
    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "event_type", nullable = false, length = 120)
    private String eventType;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "repair_request_id", nullable = false)
    private UUID repairRequestId;

    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;

    @Column(name = "processing_status", nullable = false, length = 32)
    private String processingStatus;

    @Column(name = "snapshot_json", nullable = false, columnDefinition = "jsonb")
    private String snapshotJson;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "validated_at", nullable = false)
    private Instant validatedAt;

    protected MatchingEventInboxEntity() {
    }

    public MatchingEventInboxEntity(
            UUID eventId,
            String eventType,
            int schemaVersion,
            Instant occurredAt,
            UUID repairRequestId,
            UUID assessmentId,
            String processingStatus,
            String snapshotJson,
            Instant receivedAt,
            Instant validatedAt) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.schemaVersion = schemaVersion;
        this.occurredAt = occurredAt;
        this.repairRequestId = repairRequestId;
        this.assessmentId = assessmentId;
        this.processingStatus = processingStatus;
        this.snapshotJson = snapshotJson;
        this.receivedAt = receivedAt;
        this.validatedAt = validatedAt;
    }

    public UUID getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public int getSchemaVersion() { return schemaVersion; }
    public Instant getOccurredAt() { return occurredAt; }
    public UUID getRepairRequestId() { return repairRequestId; }
    public UUID getAssessmentId() { return assessmentId; }
    public String getProcessingStatus() { return processingStatus; }
    public String getSnapshotJson() { return snapshotJson; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getValidatedAt() { return validatedAt; }
}
