package com.fixforward.matching.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CustomerMatchingResultServiceTest {

    private final MatchingResultRepository repository = mock(MatchingResultRepository.class);
    private final CustomerMatchingResultService service =
            new CustomerMatchingResultService(repository, new ObjectMapper());

    @Test
    void returnsResultOnlyWhenRepairRequestAndCustomerOwnershipMatch() {
        UUID requestId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();
        MatchingResultEntity entity = mock(MatchingResultEntity.class);
        when(repository.findByRepairRequestIdAndCustomerId(requestId, customerId))
                .thenReturn(Optional.of(entity));
        when(entity.getRepairRequestId()).thenReturn(requestId);
        when(entity.getAssessmentId()).thenReturn(assessmentId);
        when(entity.getOutcome()).thenReturn("MATCHED");
        when(entity.getRankingVersion()).thenReturn(1);
        when(entity.getEvaluatedAt()).thenReturn(Instant.parse("2026-12-06T12:00:00Z"));
        when(entity.getResultJson()).thenReturn("{\"outcome\":\"MATCHED\",\"candidates\":[]}");

        var response = service.getResult(requestId, customerId);

        assertEquals(requestId, response.repairRequestId());
        assertEquals(assessmentId, response.assessmentId());
        assertEquals("MATCHED", response.outcome());
        assertEquals(1, response.rankingVersion());
        assertEquals("MATCHED", response.result().get("outcome").asText());
        verify(repository).findByRepairRequestIdAndCustomerId(requestId, customerId);
    }

    @Test
    void hidesMissingAndOtherCustomersResultsBehindNotFound() {
        UUID requestId = UUID.randomUUID();
        UUID differentCustomerId = UUID.randomUUID();
        when(repository.findByRepairRequestIdAndCustomerId(requestId, differentCustomerId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.getResult(requestId, differentCustomerId));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(repository).findByRepairRequestIdAndCustomerId(requestId, differentCustomerId);
    }

    @Test
    void rejectsMissingCustomerIdentity() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.getResult(UUID.randomUUID(), null));
        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verifyNoInteractions(repository);
    }
}
