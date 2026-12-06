package com.fixforward.matching.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fixforward.matching.domain.MatchingEngine;
import com.fixforward.matching.event.RepairRequestReadyForMatchingEvent;
import com.fixforward.matching.repository.MatchingEventInboxRepository;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MatchingPersistenceServiceTest {
    @Mock MatchingEventInboxRepository inboxRepository;
    @Mock MatchingResultRepository resultRepository;

    @Test
    void persistsInboxAndResultTogetherWhenEventIsNew() {
        var service = new MatchingPersistenceService(inboxRepository, resultRepository);
        var requestId = UUID.randomUUID();
        var assessmentId = UUID.randomUUID();
        var customerId = UUID.randomUUID();
        var event = new RepairRequestReadyForMatchingEvent(UUID.randomUUID(),
                RepairRequestReadyForMatchingEvent.EVENT_TYPE,
                RepairRequestReadyForMatchingEvent.SCHEMA_VERSION,
                Instant.now(), requestId, assessmentId);
        var evaluation = new MatchingEngine.Evaluation(
                requestId, assessmentId, "MATCHED", 1, List.of());
        when(inboxRepository.insertIfAbsent(any(), anyString(), anyInt(), any(), any(), any(),
                anyString(), anyString(), any(), any())).thenReturn(1);
        when(resultRepository.upsertEvaluation(any(), eq(requestId), eq(customerId), eq(assessmentId),
                eq("MATCHED"), eq(1), eq("{\"outcome\":\"MATCHED\"}"))).thenReturn(1);

        assertTrue(service.persist(event, evaluation, customerId, "{\"snapshot\":true}",
                "{\"outcome\":\"MATCHED\"}"));

        verify(inboxRepository).insertIfAbsent(eq(event.eventId()), eq(event.eventType()),
                eq(event.schemaVersion()), eq(event.occurredAt()), eq(requestId), eq(assessmentId),
                eq("MATCHED"), eq("{\"snapshot\":true}"), any(), any());
        verify(resultRepository).upsertEvaluation(any(), eq(requestId), eq(customerId), eq(assessmentId),
                eq("MATCHED"), eq(1), eq("{\"outcome\":\"MATCHED\"}"));
    }

    @Test
    void duplicateConcurrentEventDoesNotOverwriteResult() {
        var service = new MatchingPersistenceService(inboxRepository, resultRepository);
        var event = new RepairRequestReadyForMatchingEvent(UUID.randomUUID(),
                RepairRequestReadyForMatchingEvent.EVENT_TYPE,
                RepairRequestReadyForMatchingEvent.SCHEMA_VERSION,
                Instant.now(), UUID.randomUUID(), UUID.randomUUID());
        var evaluation = new MatchingEngine.Evaluation(
                event.repairRequestId(), event.assessmentId(), "MATCHED", 1, List.of());
        when(inboxRepository.insertIfAbsent(any(), anyString(), anyInt(), any(), any(), any(),
                anyString(), anyString(), any(), any())).thenReturn(0);

        assertTrue(!service.persist(event, evaluation, UUID.randomUUID(), "{}", "{}"));
        verifyNoInteractions(resultRepository);
    }
}
