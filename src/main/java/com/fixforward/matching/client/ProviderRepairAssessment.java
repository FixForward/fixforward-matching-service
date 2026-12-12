package com.fixforward.matching.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Completed, validated AI assessment details for an eligible provider. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProviderRepairAssessment(
        UUID assessmentId,
        UUID repairRequestId,
        String schemaVersion,
        Instant generatedAt,
        AssessmentFields assessment) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AssessmentFields(
            String faultSummary,
            List<PossibleCause> possibleCauses,
            String urgency,
            List<String> troubleshootingGuidance,
            List<String> missingInformation,
            List<String> followUpQuestions,
            List<String> recommendedNextSteps,
            List<String> safetyWarnings,
            BigDecimal confidence,
            String uncertaintyNotes,
            String faultCategory,
            List<String> requiredSkills) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PossibleCause(String cause, String reasoning, BigDecimal confidence) {}
}
