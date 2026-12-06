package com.fixforward.matching.service;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.dto.MatchingResultResponse;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Retrieves only the matching result owned by the authenticated customer. */
@Service
public class CustomerMatchingResultService {
    private final MatchingResultRepository repository;
    private final ObjectMapper objectMapper;

    public CustomerMatchingResultService(
            MatchingResultRepository repository,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public MatchingResultResponse getResult(UUID repairRequestId, UUID customerId) {
        if (repairRequestId == null || customerId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer identity is required");
        }

        MatchingResultEntity entity = repository
                .findByRepairRequestIdAndCustomerId(repairRequestId, customerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "MATCHING_RESULT_NOT_FOUND"));

        try {
            JsonNode result = objectMapper.readTree(entity.getResultJson());
            return new MatchingResultResponse(entity.getRepairRequestId(), entity.getAssessmentId(),
                    entity.getOutcome(), entity.getRankingVersion(), entity.getEvaluatedAt(), result);
        } catch (Exception exception) {
            throw new IllegalStateException("Persisted matching result contains invalid JSON", exception);
        }
    }
}
