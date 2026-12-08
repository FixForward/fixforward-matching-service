package com.fixforward.matching.service;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Checks the persisted deterministic candidate set; caller-supplied provider IDs are never trusted. */
@Service
public class InternalQuotationEligibilityService {
    private final MatchingResultRepository repository;
    private final ObjectMapper objectMapper;

    public InternalQuotationEligibilityService(
            MatchingResultRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public boolean isEligibleProvider(UUID repairRequestId, UUID providerId) {
        MatchingResultEntity result = repository.findByRepairRequestId(repairRequestId).orElse(null);
        if (result == null || !"MATCHED".equals(result.getOutcome())) return false;
        try {
            JsonNode root = objectMapper.readTree(result.getResultJson());
            if (!repairRequestId.toString().equals(root.path("repairRequestId").asText())
                    || !result.getOutcome().equals(root.path("outcome").asText())) return false;
            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray()) return false;
            for (JsonNode candidate : candidates) {
                if (providerId.toString().equals(candidate.path("providerId").asText())) return true;
            }
            return false;
        } catch (Exception exception) {
            throw new IllegalStateException("Persisted matching result is invalid; refusing provider authorization.", exception);
        }
    }
}
