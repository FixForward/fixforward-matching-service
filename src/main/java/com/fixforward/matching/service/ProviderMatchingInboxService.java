package com.fixforward.matching.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.client.ProviderRepairRequestDetails;
import com.fixforward.matching.client.ProviderProductSnapshot;
import com.fixforward.matching.client.ProductProviderSnapshotClient;
import com.fixforward.matching.client.DocumentProviderPreviewClient;
import com.fixforward.matching.client.ProviderDocumentPreview;
import com.fixforward.matching.client.AssessmentProviderSnapshotClient;
import com.fixforward.matching.client.ProviderRepairAssessment;
import com.fixforward.matching.client.RepairRequestMatchingSnapshotClient;
import com.fixforward.matching.dto.ProviderRepairRequestMatchResponse;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.springframework.stereotype.Service;

/** Returns only candidate entries belonging to one authenticated provider. */
@Service
public class ProviderMatchingInboxService {
    private final MatchingResultRepository repository;
    private final ObjectMapper objectMapper;
    private final RepairRequestMatchingSnapshotClient requestDetailsClient;
    private final ProductProviderSnapshotClient productSnapshotClient;
    private final DocumentProviderPreviewClient documentPreviewClient;
    private final AssessmentProviderSnapshotClient assessmentClient;

    public ProviderMatchingInboxService(
            MatchingResultRepository repository,
            ObjectMapper objectMapper,
            RepairRequestMatchingSnapshotClient requestDetailsClient,
            ProductProviderSnapshotClient productSnapshotClient,
            DocumentProviderPreviewClient documentPreviewClient,
            AssessmentProviderSnapshotClient assessmentClient) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.requestDetailsClient = requestDetailsClient;
        this.productSnapshotClient = productSnapshotClient;
        this.documentPreviewClient = documentPreviewClient;
        this.assessmentClient = assessmentClient;
    }

    public List<ProviderRepairRequestMatchResponse> getInbox(UUID providerId) {
        if (providerId == null) throw new IllegalArgumentException("providerId is required");
        List<ProviderRepairRequestMatchResponse> response = new ArrayList<>();
        for (MatchingResultEntity entity : repository.findAllByOutcomeOrderByEvaluatedAtDesc("MATCHED")) {
            try {
                JsonNode result = objectMapper.readTree(entity.getResultJson());
                JsonNode candidates = result.path("candidates");
                if (!candidates.isArray()) continue;
                ProviderRepairRequestDetails details = null;
                ProviderProductSnapshot product = null;
                List<ProviderDocumentPreview> attachmentPreviews = null;
                ProviderRepairAssessment assessment = null;
                for (JsonNode candidate : candidates) {
                    if (providerId.toString().equals(candidate.path("providerId").asText())) {
                        if (details == null) {
                            details = requestDetailsClient.getProviderDetails(entity.getRepairRequestId());
                            product = productSnapshotClient.getSnapshot(details.productId());
                            attachmentPreviews = details.attachmentDocumentIds().stream()
                                    .map(documentPreviewClient::getPreview).flatMap(java.util.Optional::stream).toList();
                            assessment = assessmentClient.getAssessment(
                                    entity.getAssessmentId(), entity.getRepairRequestId());
                        }
                        response.add(new ProviderRepairRequestMatchResponse(
                                entity.getRepairRequestId(), entity.getAssessmentId(), entity.getOutcome(),
                                entity.getRankingVersion(), entity.getEvaluatedAt(), candidate.deepCopy(), details, product, attachmentPreviews, assessment));
                    }
                }
            } catch (Exception exception) {
                if (exception instanceof IllegalStateException illegalState) throw illegalState;
                throw new IllegalStateException(
                        "Could not build provider inbox result for " + entity.getRepairRequestId(),
                        exception);
            }
        }
        return List.copyOf(response);
    }
}
