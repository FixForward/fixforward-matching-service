package com.fixforward.matching.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.client.ProviderRepairRequestDetails;
import com.fixforward.matching.client.ProviderProductSnapshot;
import com.fixforward.matching.client.ProductProviderSnapshotClient;
import com.fixforward.matching.client.DocumentProviderPreviewClient;
import com.fixforward.matching.client.ProviderDocumentPreview;
import com.fixforward.matching.client.ProviderRepairAssessment;
import com.fixforward.matching.client.AssessmentProviderSnapshotClient;
import com.fixforward.matching.client.RepairRequestMatchingSnapshotClient;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.junit.jupiter.api.Test;

class ProviderMatchingInboxServiceTest {
    private final MatchingResultRepository repository = mock(MatchingResultRepository.class);
    private final RepairRequestMatchingSnapshotClient requestDetailsClient =
            mock(RepairRequestMatchingSnapshotClient.class);
    private final ProductProviderSnapshotClient productSnapshotClient =
            mock(ProductProviderSnapshotClient.class);
    private final DocumentProviderPreviewClient documentPreviewClient =
            mock(DocumentProviderPreviewClient.class);
    private final AssessmentProviderSnapshotClient assessmentClient =
            mock(AssessmentProviderSnapshotClient.class);
    private final ProviderMatchingInboxService service =
            new ProviderMatchingInboxService(repository, new ObjectMapper(), requestDetailsClient, productSnapshotClient, documentPreviewClient, assessmentClient);

    @Test
    void returnsOnlyCandidatesForAuthenticatedProviderWithAuthorisedRequestDetails() {
        UUID providerId = UUID.randomUUID();
        UUID otherProviderId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();
        MatchingResultEntity matched = mock(MatchingResultEntity.class);
        when(matched.getRepairRequestId()).thenReturn(requestId);
        when(matched.getAssessmentId()).thenReturn(assessmentId);
        when(matched.getOutcome()).thenReturn("MATCHED");
        when(matched.getRankingVersion()).thenReturn(1);
        when(matched.getEvaluatedAt()).thenReturn(Instant.parse("2026-12-12T10:00:00Z"));
        when(matched.getResultJson()).thenReturn("""
                {"outcome":"MATCHED","candidates":[
                  {"providerId":"%s","providerName":"My Provider","technicianId":"%s"},
                  {"providerId":"%s","providerName":"Other Provider","technicianId":"%s"}
                ]}
                """.formatted(providerId, UUID.randomUUID(), otherProviderId, UUID.randomUUID()));
        when(repository.findAllByOutcomeOrderByEvaluatedAtDesc("MATCHED")).thenReturn(List.of(matched));
        UUID productId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        var details = new ProviderRepairRequestDetails(
                requestId, productId, UUID.randomUUID(), assessmentId, "DRAIN_FAILURE",
                List.of("Plumbing"), new ProviderRepairRequestDetails.ServiceLocation(
                        "Hyderabad", "Telangana", "500001", "IN"),
                new ProviderRepairRequestDetails.FaultDetails(
                        UUID.randomUUID(), "Washer does not drain", "E21", "Humming noise"),
                List.of(documentId), LocalDateTime.now(), LocalDateTime.now());
        when(requestDetailsClient.getProviderDetails(requestId)).thenReturn(details);
        when(productSnapshotClient.getSnapshot(productId)).thenReturn(new ProviderProductSnapshot(
                productId, "Washing machine", "Front load", UUID.randomUUID(), "Laundry",
                UUID.randomUUID(), "EcoWash 8kg", "EW-800", "FixBrand", null, null, "Manufacturer", "ACTIVE"));
        when(documentPreviewClient.getPreview(documentId)).thenReturn(java.util.Optional.of(new ProviderDocumentPreview(
                documentId, "REPAIR_PHOTO", "repair.jpg", "image/jpeg", 100L,
                "https://storage.example.test/preview", Instant.now().plusSeconds(300))));
        when(assessmentClient.getAssessment(assessmentId, requestId)).thenReturn(new ProviderRepairAssessment(
                assessmentId, requestId, "2", Instant.now(), new ProviderRepairAssessment.AssessmentFields(
                "Washer drain failure", List.of(new ProviderRepairAssessment.PossibleCause(
                "Blocked drain filter", "Debris may block drainage", java.math.BigDecimal.valueOf(0.82))),
                "MODERATE", List.of("Inspect the drain filter"), List.of(), List.of(),
                List.of("Inspect the filter"), List.of("Disconnect power before inspection"),
                java.math.BigDecimal.valueOf(0.82), "On-site inspection is required", "PLUMBING", List.of("Plumbing"))));

        var inbox = service.getInbox(providerId);

        assertEquals(1, inbox.size());
        assertEquals(requestId, inbox.get(0).repairRequestId());
        assertEquals(providerId.toString(), inbox.get(0).candidate().path("providerId").asText());
        assertEquals("My Provider", inbox.get(0).candidate().path("providerName").asText());
        assertEquals("Washer does not drain",
                inbox.get(0).requestDetails().faultDetails().faultDescription());
        assertEquals("FixBrand", inbox.get(0).product().brandName());
        assertEquals("ACTIVE", inbox.get(0).product().warrantyStatus());
        assertEquals("https://storage.example.test/preview", inbox.get(0).attachmentPreviews().get(0).previewUrl());
        assertEquals("Washer drain failure", inbox.get(0).assessment().assessment().faultSummary());
        verify(requestDetailsClient).getProviderDetails(requestId);
    }

    @Test
    void doesNotExposeNoEligibleProviderResults() {
        when(repository.findAllByOutcomeOrderByEvaluatedAtDesc("MATCHED")).thenReturn(List.of());
        assertEquals(List.of(), service.getInbox(UUID.randomUUID()));
        verifyNoInteractions(requestDetailsClient, productSnapshotClient, documentPreviewClient, assessmentClient);
    }

    @Test
    void rejectsMissingProviderIdentity() {
        assertThrows(IllegalArgumentException.class, () -> service.getInbox(null));
        verifyNoInteractions(repository, requestDetailsClient, productSnapshotClient, documentPreviewClient, assessmentClient);
    }
}
