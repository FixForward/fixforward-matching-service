package com.fixforward.matching.event;

import java.nio.charset.StandardCharsets;

import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.client.RepairRequestMatchingSnapshotClient;
import com.fixforward.matching.domain.MatchingEngine;
import com.fixforward.matching.repository.MatchingEventInboxRepository;
import com.fixforward.matching.service.MatchingOrchestrationService;
import com.fixforward.matching.service.MatchingPersistenceService;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.stereotype.Service;

/** Validates readiness events, performs remote reads, then persists atomically. */
@Service
public class RepairRequestReadyForMatchingEventHandler {

    private final MatchingEventInboxRepository inboxRepository;
    private final RepairRequestMatchingSnapshotClient snapshotClient;
    private final MatchingOrchestrationService orchestrationService;
    private final MatchingPersistenceService persistenceService;
    private final MessageConverter messageConverter;

    public RepairRequestReadyForMatchingEventHandler(
            MatchingEventInboxRepository inboxRepository,
            RepairRequestMatchingSnapshotClient snapshotClient,
            MatchingOrchestrationService orchestrationService,
            MatchingPersistenceService persistenceService,
            MessageConverter matchingRabbitMessageConverter) {
        this.inboxRepository = inboxRepository;
        this.snapshotClient = snapshotClient;
        this.orchestrationService = orchestrationService;
        this.persistenceService = persistenceService;
        this.messageConverter = matchingRabbitMessageConverter;
    }

    public void handle(RepairRequestReadyForMatchingEvent event) {
        validateEnvelope(event);
        if (inboxRepository.existsById(event.eventId())) return;

        RepairRequestMatchingSnapshot snapshot = snapshotClient.getSnapshot(event.repairRequestId());
        if (!event.repairRequestId().equals(snapshot.repairRequestId())
                || !event.assessmentId().equals(snapshot.assessmentId())) {
            throw new IllegalStateException(
                    "Readiness event identifiers do not match the authoritative Repair Request snapshot.");
        }

        // Both HTTP calls and deterministic evaluation complete before opening the persistence transaction.
        MatchingEngine.Evaluation evaluation = orchestrationService.evaluate(snapshot);
        String snapshotJson = serialize(snapshot);
        String resultJson = serialize(evaluation);
        persistenceService.persist(event, evaluation, snapshot.customerId(), snapshotJson, resultJson);
    }

    private String serialize(Object value) {
        Message serialized = messageConverter.toMessage(value, new MessageProperties());
        return new String(serialized.getBody(), StandardCharsets.UTF_8);
    }

    private void validateEnvelope(RepairRequestReadyForMatchingEvent event) {
        if (event == null || event.eventId() == null || event.repairRequestId() == null
                || event.assessmentId() == null || event.occurredAt() == null
                || !RepairRequestReadyForMatchingEvent.EVENT_TYPE.equals(event.eventType())
                || event.schemaVersion() != RepairRequestReadyForMatchingEvent.SCHEMA_VERSION) {
            throw new IllegalArgumentException(
                    "Invalid or unsupported RepairRequestReadyForMatching event envelope.");
        }
    }
}
