package com.fixforward.matching.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fixforward.matching.client.ProviderDocumentPreview;
import com.fixforward.matching.client.ProviderProductSnapshot;
import com.fixforward.matching.client.ProviderRepairRequestDetails;
import com.fixforward.matching.client.ProviderRepairAssessment;

/** One provider-specific ranked technician candidate and its authorised repair context. */
public record ProviderRepairRequestMatchResponse(
        UUID repairRequestId,
        UUID assessmentId,
        String outcome,
        int rankingVersion,
        Instant evaluatedAt,
        JsonNode candidate,
        ProviderRepairRequestDetails requestDetails,
        ProviderProductSnapshot product,
        List<ProviderDocumentPreview> attachmentPreviews,
        ProviderRepairAssessment assessment) {
}
