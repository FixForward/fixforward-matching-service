package com.fixforward.matching.client;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.client.RestClient;

@Component
public class AssessmentProviderSnapshotClient {
    private final RestClient restClient;

    public AssessmentProviderSnapshotClient(@Qualifier("aiRestClient") RestClient aiRestClient) {
        this.restClient = aiRestClient;
    }

    public ProviderRepairAssessment getAssessment(UUID assessmentId, UUID repairRequestId) {
        if (assessmentId == null || repairRequestId == null) {
            throw new IllegalArgumentException("assessmentId and repairRequestId are required");
        }
        ProviderRepairAssessment response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/v1/assessments/{assessmentId}/provider-summary")
                        .queryParam("repairRequestId", repairRequestId)
                        .build(assessmentId))
                .retrieve()
                .body(ProviderRepairAssessment.class);
        if (response == null || !assessmentId.equals(response.assessmentId())
                || !repairRequestId.equals(response.repairRequestId())) {
            throw new IllegalStateException("AI Service returned an invalid provider assessment");
        }
        return response;
    }
}
