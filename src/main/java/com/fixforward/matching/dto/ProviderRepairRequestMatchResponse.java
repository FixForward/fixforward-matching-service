package com.fixforward.matching.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

/** One provider-specific ranked technician candidate for a matched repair request. */
public record ProviderRepairRequestMatchResponse(
        UUID repairRequestId,
        UUID assessmentId,
        String outcome,
        int rankingVersion,
        Instant evaluatedAt,
        JsonNode candidate) {
}
