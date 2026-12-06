package com.fixforward.matching.event;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.client.RepairRequestMatchingSnapshotClient;
import com.fixforward.matching.domain.MatchingEngine;
import com.fixforward.matching.entity.MatchingEventInboxEntity;
import com.fixforward.matching.repository.MatchingEventInboxRepository;
import com.fixforward.matching.service.MatchingOrchestrationService;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Validates readiness events and runs the provider matching workflow exactly once per event ID. */
@Service
public class RepairRequestReadyForMatchingEventHandler {

    private final MatchingEventInboxRepository inboxRepository;
    private final RepairRequestMatchingSnapshotClient snapshotClient;
    private final MatchingOrchestrationService orchestrationService;
    private final MessageConverter messageConverter;

    public RepairRequestReadyForMatchingEventHandler(
            MatchingEventInboxRepository inboxRepository,
            RepairRequestMatchingSnapshotClient snapshotClient,
            MatchingOrchestrationService orchestrationService,
            MessageConverter matchingRabbitMessageConverter) {
        this.inboxRepository = inboxRepository;
        this.snapshotClient = snapshotClient;
        this.orchestrationService = orchestrationService;
        this.messageConverter = matchingRabbitMessageConverter;
    }

    @Transactional
    public void handle(RepairRequestReadyForMatchingEvent event) {
        validateEnvelope(event);
        if (inboxRepository.existsById(event.eventId())) return;

        RepairRequestMatchingSnapshot snapshot = snapshotClient.getSnapshot(event.repairRequestId());
        if (!event.repairRequestId().equals(snapshot.repairRequestId())
                || !event.assessmentId().equals(snapshot.assessmentId())) {
            throw new IllegalStateException(
                    "Readiness event identifiers do not match the authoritative Repair Request snapshot.");
        }

        MatchingEngine.Evaluation evaluation = orchestrationService.evaluateAndPersist(snapshot);
        Message serializedSnapshot = messageConverter.toMessage(snapshot, new MessageProperties());
        String snapshotJson = new String(serializedSnapshot.getBody(), StandardCharsets.UTF_8);

        MatchingEventInboxEntity inboxEntry = new MatchingEventInboxEntity(
                event.eventId(), event.eventType(), event.schemaVersion(), event.occurredAt(),
                event.repairRequestId(), event.assessmentId(), evaluation.outcome(),
                snapshotJson, Instant.now(), Instant.now());
        try {
            inboxRepository.saveAndFlush(inboxEntry);
        } catch (DataIntegrityViolationException duplicateDeliveryRace) {
            throw duplicateDeliveryRace;
        }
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
