package com.fixforward.matching.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.client.RepairRequestMatchingSnapshotClient;
import com.fixforward.matching.entity.MatchingEventInboxEntity;
import com.fixforward.matching.repository.MatchingEventInboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;

import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class RepairRequestReadyForMatchingEventHandlerTest {

    @Mock
    private MatchingEventInboxRepository inboxRepository;
    @Mock
    private RepairRequestMatchingSnapshotClient snapshotClient;

    private RepairRequestReadyForMatchingEventHandler handler;
    private UUID eventId;
    private UUID requestId;
    private UUID assessmentId;

    @BeforeEach
    void setUp() {
        MessageConverter converter = new JacksonJsonMessageConverter();
        handler = new RepairRequestReadyForMatchingEventHandler(
                inboxRepository, snapshotClient, converter);
        eventId = UUID.fromString("10000000-0000-0000-0000-000000000001");
        requestId = UUID.fromString("20000000-0000-0000-0000-000000000002");
        assessmentId = UUID.fromString("30000000-0000-0000-0000-000000000003");
    }

    @Test
    void fetchesAuthoritativeSnapshotAndPersistsInboxEntry() {
        var event = validEvent();
        when(inboxRepository.existsById(eventId)).thenReturn(false);
        when(snapshotClient.getSnapshot(requestId)).thenReturn(snapshot());

        handler.handle(event);

        verify(snapshotClient).getSnapshot(requestId);
        ArgumentCaptor<MatchingEventInboxEntity> captor =
                ArgumentCaptor.forClass(MatchingEventInboxEntity.class);
        verify(inboxRepository).saveAndFlush(captor.capture());
        assertEquals(eventId, captor.getValue().getEventId());
        assertEquals(requestId, captor.getValue().getRepairRequestId());
        assertEquals(RepairRequestReadyForMatchingEventHandler.SNAPSHOT_VALIDATED,
                captor.getValue().getProcessingStatus());
        org.junit.jupiter.api.Assertions.assertTrue(
                captor.getValue().getSnapshotJson().contains("READY_FOR_MATCHING"));
    }

    @Test
    void duplicateEventDoesNotCallSnapshotServiceOrWriteAgain() {
        when(inboxRepository.existsById(eventId)).thenReturn(true);

        handler.handle(validEvent());

        verify(snapshotClient, never()).getSnapshot(any());
        verify(inboxRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsUnknownSchemaVersionBeforeCallingUpstream() {
        var event = new RepairRequestReadyForMatchingEvent(
                eventId, RepairRequestReadyForMatchingEvent.EVENT_TYPE, 2,
                Instant.parse("2026-12-06T12:00:00Z"), requestId, assessmentId);

        assertThrows(IllegalArgumentException.class, () -> handler.handle(event));
        verify(snapshotClient, never()).getSnapshot(any());
    }

    private RepairRequestReadyForMatchingEvent validEvent() {
        return new RepairRequestReadyForMatchingEvent(
                eventId, RepairRequestReadyForMatchingEvent.EVENT_TYPE,
                RepairRequestReadyForMatchingEvent.SCHEMA_VERSION,
                Instant.parse("2026-12-06T12:00:00Z"), requestId, assessmentId);
    }

    private RepairRequestMatchingSnapshot snapshot() {
        return new RepairRequestMatchingSnapshot(
                requestId, "READY_FOR_MATCHING", assessmentId,
                UUID.fromString("40000000-0000-0000-0000-000000000004"),
                UUID.fromString("50000000-0000-0000-0000-000000000005"),
                "PLUMBING", List.of("pump repair"),
                new RepairRequestMatchingSnapshot.ServiceLocation(
                        "Hyderabad", "Telangana", "500001", "IN"), 1);
    }
}
