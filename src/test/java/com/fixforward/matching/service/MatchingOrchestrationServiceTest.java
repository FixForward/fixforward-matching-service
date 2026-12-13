package com.fixforward.matching.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fixforward.matching.client.ProviderMatchingSnapshot;
import com.fixforward.matching.client.ProviderMatchingSnapshotClient;
import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.domain.MatchingEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MatchingOrchestrationServiceTest {
    @Mock ProviderMatchingSnapshotClient providerClient;
    private MatchingOrchestrationService service;
    private final UUID requestId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private final Instant requestedStart = Instant.parse("2030-01-01T10:00:00Z");
    private final Instant requestedEnd = Instant.parse("2030-01-01T12:00:00Z");

    @BeforeEach
    void setUp() {
        service = new MatchingOrchestrationService(providerClient, new MatchingEngine());
    }

    @Test
    void evaluatesRankedEligibleTechnicianWithoutPersistingInsideRemoteCallWorkflow() {
        var provider = new ProviderMatchingSnapshot(UUID.randomUUID(), "Verified Plumbing",
                true, "VERIFIED", List.of(categoryId),
                List.of(new ProviderMatchingSnapshot.ServiceArea(
                        "Hyderabad", "Telangana", "500001", true)),
                List.of(new ProviderMatchingSnapshot.Technician(UUID.randomUUID(), true,
                        List.of(new ProviderMatchingSnapshot.Skill("pump repair", "EXPERT", 6)),
                        true, requestedStart, requestedEnd, "Asia/Kolkata")), null);
        when(providerClient.getCandidates(eq(categoryId), eq("Hyderabad"), eq("Telangana"),
                eq("500001"), eq(requestedStart), eq(requestedEnd))).thenReturn(List.of(provider));

        var evaluation = service.evaluate(request());

        assertEquals("MATCHED", evaluation.outcome());
        assertEquals(1, evaluation.candidates().size());
        verify(providerClient).getCandidates(eq(categoryId), eq("Hyderabad"), eq("Telangana"),
                eq("500001"), eq(requestedStart), eq(requestedEnd));
    }

    @Test
    void returnsNoEligibleProvidersWhenProviderListIsEmpty() {
        when(providerClient.getCandidates(any(), anyString(), anyString(), any(), any(), any()))
                .thenReturn(List.of());

        var evaluation = service.evaluate(request());

        assertEquals("NO_ELIGIBLE_PROVIDERS", evaluation.outcome());
    }

    private RepairRequestMatchingSnapshot request() {
        return new RepairRequestMatchingSnapshot(requestId, UUID.randomUUID(), "READY_FOR_MATCHING",
                assessmentId, UUID.randomUUID(), categoryId, "PLUMBING", List.of("pump repair"),
                new RepairRequestMatchingSnapshot.ServiceLocation(
                        "Hyderabad", "Telangana", "500001", "IN"),
                requestedStart, requestedEnd, 2);
    }
}
