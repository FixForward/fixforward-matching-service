package com.fixforward.matching.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.client.ProviderMatchingSnapshot;
import com.fixforward.matching.client.ProviderMatchingSnapshotClient;
import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.domain.MatchingEngine;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MatchingOrchestrationServiceTest {
    @Mock ProviderMatchingSnapshotClient providerClient;
    @Mock MatchingResultRepository resultRepository;
    private MatchingOrchestrationService service;

    private final UUID requestId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new MatchingOrchestrationService(
                providerClient, new MatchingEngine(), resultRepository, new ObjectMapper());
    }

    @Test
    void persistsRankedEligibleTechnician() {
        var request = request();
        var provider = new ProviderMatchingSnapshot(
                UUID.randomUUID(), "Verified Plumbing", true, "VERIFIED", List.of(categoryId),
                List.of(new ProviderMatchingSnapshot.ServiceArea("Hyderabad", "Telangana", "500001", true)),
                List.of(new ProviderMatchingSnapshot.Technician(
                        UUID.randomUUID(), true,
                        List.of(new ProviderMatchingSnapshot.Skill("pump repair", "EXPERT", 6)),
                        true, Instant.now(), "Asia/Kolkata")), null);
        when(providerClient.getCandidates(eq(categoryId), eq("Hyderabad"), eq("Telangana"),
                eq("500001"), any())).thenReturn(List.of(provider));
        when(resultRepository.findByRepairRequestId(requestId)).thenReturn(Optional.empty());

        var evaluation = service.evaluateAndPersist(request);

        assertEquals("MATCHED", evaluation.outcome());
        assertEquals(1, evaluation.candidates().size());
        verify(resultRepository).save(argThat(saved -> saved.getOutcome().equals("MATCHED")
                && saved.getRepairRequestId().equals(requestId)));
    }

    @Test
    void persistsNoEligibleProvidersOutcomeWhenProviderListIsEmpty() {
        when(providerClient.getCandidates(any(), anyString(), anyString(), any(), any()))
                .thenReturn(List.of());
        when(resultRepository.findByRepairRequestId(requestId)).thenReturn(Optional.empty());

        var evaluation = service.evaluateAndPersist(request());

        assertEquals("NO_ELIGIBLE_PROVIDERS", evaluation.outcome());
        verify(resultRepository).save(argThat(saved ->
                saved.getOutcome().equals("NO_ELIGIBLE_PROVIDERS")));
    }

    @Test
    void updatesExistingLogicalResultForNewAssessment() {
        var existing = new MatchingResultEntity(requestId, UUID.randomUUID(),
                "MATCHED", 1, "{}");
        when(providerClient.getCandidates(any(), anyString(), anyString(), any(), any()))
                .thenReturn(List.of());
        when(resultRepository.findByRepairRequestId(requestId)).thenReturn(Optional.of(existing));

        service.evaluateAndPersist(request());

        assertEquals(assessmentId, existing.getAssessmentId());
        assertEquals("NO_ELIGIBLE_PROVIDERS", existing.getOutcome());
        verify(resultRepository).save(existing);
    }

    private RepairRequestMatchingSnapshot request() {
        return new RepairRequestMatchingSnapshot(requestId, "READY_FOR_MATCHING",
                assessmentId, UUID.randomUUID(), categoryId, "PLUMBING",
                List.of("pump repair"),
                new RepairRequestMatchingSnapshot.ServiceLocation(
                        "Hyderabad", "Telangana", "500001", "IN"), 1);
    }
}
