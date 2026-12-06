package com.fixforward.matching.service;

import java.time.Instant;
import java.util.UUID;

import com.fixforward.matching.domain.MatchingEngine;
import com.fixforward.matching.event.RepairRequestReadyForMatchingEvent;
import com.fixforward.matching.repository.MatchingEventInboxRepository;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists the result and inbox marker atomically after all remote reads/evaluation finish.
 * PostgreSQL ON CONFLICT statements make both event de-duplication and result upsert race-safe.
 */
@Service
public class MatchingPersistenceService {
    private final MatchingEventInboxRepository inboxRepository;
    private final MatchingResultRepository resultRepository;

    public MatchingPersistenceService(
            MatchingEventInboxRepository inboxRepository,
            MatchingResultRepository resultRepository) {
        this.inboxRepository = inboxRepository;
        this.resultRepository = resultRepository;
    }

    @Transactional
    public boolean persist(
            RepairRequestReadyForMatchingEvent event,
            MatchingEngine.Evaluation evaluation,
            UUID customerId,
            String snapshotJson,
            String resultJson) {
        Instant now = Instant.now();
        int inserted = inboxRepository.insertIfAbsent(
                event.eventId(), event.eventType(), event.schemaVersion(), event.occurredAt(),
                event.repairRequestId(), event.assessmentId(), evaluation.outcome(),
                snapshotJson, now, now);

        if (inserted == 0) {
            return false;
        }

        resultRepository.upsertEvaluation(
                UUID.randomUUID(), evaluation.repairRequestId(), customerId, evaluation.assessmentId(),
                evaluation.outcome(), evaluation.rankingVersion(), resultJson);
        return true;
    }
}
