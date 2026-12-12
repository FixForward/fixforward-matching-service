package com.fixforward.matching.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.junit.jupiter.api.Test;

class ProviderMatchingInboxServiceTest {
    private final MatchingResultRepository repository = mock(MatchingResultRepository.class);
    private final ProviderMatchingInboxService service =
            new ProviderMatchingInboxService(repository, new ObjectMapper());

    @Test
    void returnsOnlyCandidatesForAuthenticatedProvider() {
        UUID providerId = UUID.randomUUID();
        UUID otherProviderId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        MatchingResultEntity matched = mock(MatchingResultEntity.class);
        when(matched.getRepairRequestId()).thenReturn(requestId);
        when(matched.getAssessmentId()).thenReturn(UUID.randomUUID());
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

        var inbox = service.getInbox(providerId);

        assertEquals(1, inbox.size());
        assertEquals(requestId, inbox.get(0).repairRequestId());
        assertEquals(providerId.toString(), inbox.get(0).candidate().path("providerId").asText());
        assertEquals("My Provider", inbox.get(0).candidate().path("providerName").asText());
    }

    @Test
    void doesNotExposeNoEligibleProviderResults() {
        when(repository.findAllByOutcomeOrderByEvaluatedAtDesc("MATCHED")).thenReturn(List.of());
        assertEquals(List.of(), service.getInbox(UUID.randomUUID()));
    }

    @Test
    void rejectsMissingProviderIdentity() {
        assertThrows(IllegalArgumentException.class, () -> service.getInbox(null));
        verifyNoInteractions(repository);
    }
}
