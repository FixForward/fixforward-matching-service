package com.fixforward.matching.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.matching.dto.ProviderRepairRequestMatchResponse;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Returns only candidate entries belonging to one authenticated provider. */
@Service
public class ProviderMatchingInboxService {
    private final MatchingResultRepository repository;
    private final ObjectMapper objectMapper;

    public ProviderMatchingInboxService(MatchingResultRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<ProviderRepairRequestMatchResponse> getInbox(UUID providerId) {
        if (providerId == null) throw new IllegalArgumentException("providerId is required");
        List<ProviderRepairRequestMatchResponse> response = new ArrayList<>();
        for (MatchingResultEntity entity : repository.findAllByOutcomeOrderByEvaluatedAtDesc("MATCHED")) {
            try {
                JsonNode result = objectMapper.readTree(entity.getResultJson());
                JsonNode candidates = result.path("candidates");
                if (!candidates.isArray()) continue;
                for (JsonNode candidate : candidates) {
                    if (providerId.toString().equals(candidate.path("providerId").asText())) {
                        response.add(new ProviderRepairRequestMatchResponse(
                                entity.getRepairRequestId(), entity.getAssessmentId(), entity.getOutcome(),
                                entity.getRankingVersion(), entity.getEvaluatedAt(), candidate.deepCopy()));
                    }
                }
            } catch (Exception exception) {
                throw new IllegalStateException(
                        "Persisted matching result contains invalid JSON for " + entity.getRepairRequestId(),
                        exception);
            }
        }
        return List.copyOf(response);
    }
}
