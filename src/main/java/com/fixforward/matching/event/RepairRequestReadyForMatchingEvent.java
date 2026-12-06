package com.fixforward.matching.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Version 1 readiness event contract published by Repair Request Service.
 * Event data is a trigger only; matching facts are fetched from its API.
 */
public record RepairRequestReadyForMatchingEvent(
        UUID eventId,
        String eventType,
        int schemaVersion,
        Instant occurredAt,
        UUID repairRequestId,
        UUID assessmentId) {

    public static final String EVENT_TYPE = "RepairRequestReadyForMatching";
    public static final int SCHEMA_VERSION = 1;
    public static final String ROUTING_KEY = "repair-request.ready-for-matching.v1";
}
