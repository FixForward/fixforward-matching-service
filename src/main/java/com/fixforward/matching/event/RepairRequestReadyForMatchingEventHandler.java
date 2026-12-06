package com.fixforward.matching.event;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.client.RepairRequestMatchingSnapshotClient;
import com.fixforward.matching.entity.MatchingEventInboxEntity;
import com.fixforward.matching.repository.MatchingEventInboxRepository;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validates readiness notifications, fetches the authoritative snapshot,
 * and records a durable idempotency entry. Actual provider ranking is a
 * subsequent orchestration step and is deliberately not marked complete here.
 */
@Service
public class RepairRequestReadyForMatchingEventHandler {

    public static final String SNAPSHOT_VALIDATED = "SNAPSHOT_VALIDATED";

    private final MatchingEventInboxRepository inboxRepository;
    private final RepairRequestMatchingSnapshotClient snapshotClient;
    private final MessageConverter messageConverter;

    public RepairRequestReadyForMatchingEventHandler(
            MatchingEventInboxRepository inboxRepository,
            RepairRequestMatchingSnapshotClient snapshotClient,
            MessageConverter matchingRabbitMessageConverter) {
        this.inboxRepository = inboxRepository;
        this.snapshotClient = snapshotClient;
        this.messageConverter = matchingRabbitMessageConverter;
    }

    @Transactional
    public void handle(RepairRequestReadyForMatchingEvent event) {
        validateEnvelope(event);

        if (inboxRepository.existsById(event.eventId())) {
            return;
        }

        RepairRequestMatchingSnapshot snapshot =
                snapshotClient.getSnapshot(event.repairRequestId());

        if (!event.repairRequestId().equals(snapshot.repairRequestId())) {
            throw new IllegalStateException(
                    "Authoritative matching snapshot belongs to a different repair request.");
        }

        Message serializedSnapshot = messageConverter.toMessage(
                snapshot, new MessageProperties());
        String snapshotJson = new String(
                serializedSnapshot.getBody(), StandardCharsets.UTF_8);

        MatchingEventInboxEntity inboxEntry = new MatchingEventInboxEntity(
                event.eventId(),
                event.eventType(),
                event.schemaVersion(),
                event.occurredAt(),
                event.repairRequestId(),
                event.assessmentId(),
                SNAPSHOT_VALIDATED,
                snapshotJson,
                Instant.now(),
                Instant.now());

        try {
            inboxRepository.saveAndFlush(inboxEntry);
        } catch (DataIntegrityViolationException duplicateDeliveryRace) {
            // A concurrent delivery with the same event ID won the unique-key race.
            // Let the transaction roll back; Rabbit redelivery will see the durable row.
            throw duplicateDeliveryRace;
        }
    }

    private void validateEnvelope(RepairRequestReadyForMatchingEvent event) {
        if (event == null
                || event.eventId() == null
                || event.repairRequestId() == null
                || event.assessmentId() == null
                || event.occurredAt() == null
                || !RepairRequestReadyForMatchingEvent.EVENT_TYPE.equals(event.eventType())
                || event.schemaVersion() != RepairRequestReadyForMatchingEvent.SCHEMA_VERSION) {
            throw new IllegalArgumentException(
                    "Invalid or unsupported RepairRequestReadyForMatching event envelope.");
        }
    }
}
