package com.fixforward.matching.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

/** Customer-visible matching outcome; never exposes internal event/inbox data. */
public record MatchingResultResponse(
        UUID repairRequestId,
        UUID assessmentId,
        String outcome,
        int rankingVersion,
        Instant evaluatedAt,
        JsonNode result) {
}
