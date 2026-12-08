package com.fixforward.matching.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.junit.jupiter.api.Test;

class InternalQuotationEligibilityServiceTest {
    private final MatchingResultRepository repository = mock(MatchingResultRepository.class);
    private final InternalQuotationEligibilityService service =
            new InternalQuotationEligibilityService(repository, new ObjectMapper());

    @Test
    void permitsOnlyProviderIdsInPersistedMatchedCandidatesForTheSameRequest() {
        UUID requestId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();
        UUID providerId = UUID.randomUUID();
        MatchingResultEntity entity = new MatchingResultEntity(requestId, assessmentId,
                "MATCHED", 1, """
                {"repairRequestId":"%s","assessmentId":"%s","outcome":"MATCHED",
                 "candidates":[{"providerId":"%s","technicianId":"%s"}]}
                """.formatted(requestId, assessmentId, providerId, UUID.randomUUID()));
        when(repository.findByRepairRequestId(requestId)).thenReturn(Optional.of(entity));

        assertTrue(service.isEligibleProvider(requestId, providerId));
        assertFalse(service.isEligibleProvider(requestId, UUID.randomUUID()));
        assertFalse(service.isEligibleProvider(UUID.randomUUID(), providerId));
    }

    @Test
    void deniesMissingNoMatchAndMismatchedPersistedResults() {
        UUID requestId = UUID.randomUUID();
        when(repository.findByRepairRequestId(requestId)).thenReturn(Optional.empty());
        assertFalse(service.isEligibleProvider(requestId, UUID.randomUUID()));

        MatchingResultEntity noMatch = new MatchingResultEntity(requestId, UUID.randomUUID(),
                "NO_ELIGIBLE_PROVIDERS", 1, """
                {"repairRequestId":"%s","outcome":"NO_ELIGIBLE_PROVIDERS","candidates":[]}
                """.formatted(requestId));
        when(repository.findByRepairRequestId(requestId)).thenReturn(Optional.of(noMatch));
        assertFalse(service.isEligibleProvider(requestId, UUID.randomUUID()));

        MatchingResultEntity mismatched = new MatchingResultEntity(requestId, UUID.randomUUID(),
                "MATCHED", 1, """
                {"repairRequestId":"%s","outcome":"MATCHED","candidates":[{"providerId":"%s"}]}
                """.formatted(UUID.randomUUID(), UUID.randomUUID()));
        when(repository.findByRepairRequestId(requestId)).thenReturn(Optional.of(mismatched));
        assertFalse(service.isEligibleProvider(requestId, UUID.randomUUID()));
    }
}
