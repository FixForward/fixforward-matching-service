package com.fixforward.matching.event;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.client.RepairRequestMatchingSnapshotClient;
import com.fixforward.matching.domain.MatchingEngine;
import com.fixforward.matching.repository.MatchingEventInboxRepository;
import com.fixforward.matching.service.MatchingOrchestrationService;
import com.fixforward.matching.service.MatchingPersistenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;

@ExtendWith(MockitoExtension.class)
class RepairRequestReadyForMatchingEventHandlerTest {
    @Mock MatchingEventInboxRepository inboxRepository;
    @Mock RepairRequestMatchingSnapshotClient snapshotClient;
    @Mock MatchingOrchestrationService orchestrationService;
    @Mock MatchingPersistenceService persistenceService;
    private RepairRequestReadyForMatchingEventHandler handler;
    private UUID eventId;
    private UUID requestId;
    private UUID assessmentId;

    @BeforeEach
    void setUp() {
        handler = new RepairRequestReadyForMatchingEventHandler(inboxRepository, snapshotClient,
                orchestrationService, persistenceService, new JacksonJsonMessageConverter());
        eventId = UUID.fromString("10000000-0000-0000-0000-000000000001");
        requestId = UUID.fromString("20000000-0000-0000-0000-000000000002");
        assessmentId = UUID.fromString("30000000-0000-0000-0000-000000000003");
    }

    @Test
    void fetchesSnapshotEvaluatesAndPersistsCompletedInboxEntry() {
        var event = validEvent();
        var snapshot = snapshot();
        when(inboxRepository.existsById(eventId)).thenReturn(false);
        when(snapshotClient.getSnapshot(requestId)).thenReturn(snapshot);
        when(orchestrationService.evaluate(snapshot)).thenReturn(
                new MatchingEngine.Evaluation(requestId, assessmentId, "MATCHED", 1, List.of()));

        handler.handle(event);

        verify(orchestrationService).evaluate(snapshot);
        verify(persistenceService).persist(eq(event), any(MatchingEngine.Evaluation.class), any(UUID.class),
                contains("READY_FOR_MATCHING"), contains("MATCHED"));
    }

    @Test
    void duplicateEventAlreadyRecordedDoesNotCallUpstreamOrOrchestrator() {
        when(inboxRepository.existsById(eventId)).thenReturn(true);
        handler.handle(validEvent());
        verify(snapshotClient, never()).getSnapshot(any());
        verify(orchestrationService, never()).evaluate(any());
        verify(persistenceService, never()).persist(any(), any(), any(), anyString(), anyString());
    }

    @Test
    void rejectsUnknownSchemaVersionBeforeCallingUpstream() {
        var event = new RepairRequestReadyForMatchingEvent(eventId,
                RepairRequestReadyForMatchingEvent.EVENT_TYPE, 2,
                Instant.parse("2026-12-06T12:00:00Z"), requestId, assessmentId);
        assertThrows(IllegalArgumentException.class, () -> handler.handle(event));
        verify(snapshotClient, never()).getSnapshot(any());
    }

    @Test
    void rejectsSnapshotFromDifferentAssessment() {
        when(inboxRepository.existsById(eventId)).thenReturn(false);
        when(snapshotClient.getSnapshot(requestId)).thenReturn(new RepairRequestMatchingSnapshot(
                requestId, UUID.randomUUID(), "READY_FOR_MATCHING", UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), "PLUMBING", List.of("pump repair"),
                new RepairRequestMatchingSnapshot.ServiceLocation(
                        "Hyderabad", "Telangana", "500001", "IN"),
                Instant.parse("2030-01-01T10:00:00Z"), Instant.parse("2030-01-01T12:00:00Z"), 2));
        assertThrows(IllegalStateException.class, () -> handler.handle(validEvent()));
        verify(orchestrationService, never()).evaluate(any());
        verify(persistenceService, never()).persist(any(), any(), any(), anyString(), anyString());
    }

    private RepairRequestReadyForMatchingEvent validEvent() {
        return new RepairRequestReadyForMatchingEvent(eventId,
                RepairRequestReadyForMatchingEvent.EVENT_TYPE,
                RepairRequestReadyForMatchingEvent.SCHEMA_VERSION,
                Instant.parse("2026-12-06T12:00:00Z"), requestId, assessmentId);
    }

    private RepairRequestMatchingSnapshot snapshot() {
        return new RepairRequestMatchingSnapshot(requestId, UUID.fromString("60000000-0000-0000-0000-000000000006"), "READY_FOR_MATCHING", assessmentId,
                UUID.fromString("40000000-0000-0000-0000-000000000004"),
                UUID.fromString("50000000-0000-0000-0000-000000000005"),
                "PLUMBING", List.of("pump repair"),
                new RepairRequestMatchingSnapshot.ServiceLocation(
                        "Hyderabad", "Telangana", "500001", "IN"),
                Instant.parse("2030-01-01T10:00:00Z"), Instant.parse("2030-01-01T12:00:00Z"), 2);
    }
}
