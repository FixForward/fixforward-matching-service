package com.fixforward.matching.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "matching_results", uniqueConstraints = @UniqueConstraint(
        name = "uk_matching_results_repair_request", columnNames = "repair_request_id"))
public class MatchingResultEntity {
    @Id
    private UUID id;
    @Column(name = "repair_request_id", nullable = false, updatable = false)
    private UUID repairRequestId;
    @Column(name = "customer_id")
    private UUID customerId;
    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;
    @Column(nullable = false, length = 40)
    private String outcome;
    @Column(name = "ranking_version", nullable = false)
    private int rankingVersion;
    @Column(name = "result_json", nullable = false, columnDefinition = "jsonb")
    private String resultJson;
    @Column(name = "evaluated_at", nullable = false)
    private Instant evaluatedAt;

    protected MatchingResultEntity() {}
    public MatchingResultEntity(UUID repairRequestId, UUID assessmentId, String outcome,
                                int rankingVersion, String resultJson) {
        this.id = UUID.randomUUID();
        this.repairRequestId = repairRequestId;
        replaceEvaluation(assessmentId, outcome, rankingVersion, resultJson);
    }
    public void replaceEvaluation(UUID assessmentId, String outcome,
                                  int rankingVersion, String resultJson) {
        this.assessmentId = assessmentId;
        this.outcome = outcome;
        this.rankingVersion = rankingVersion;
        this.resultJson = resultJson;
        this.evaluatedAt = Instant.now();
    }
    @PrePersist
    void onCreate() { if (evaluatedAt == null) evaluatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getRepairRequestId() { return repairRequestId; }
    public UUID getCustomerId() { return customerId; }
    public UUID getAssessmentId() { return assessmentId; }
    public String getOutcome() { return outcome; }
    public int getRankingVersion() { return rankingVersion; }
    public String getResultJson() { return resultJson; }
    public Instant getEvaluatedAt() { return evaluatedAt; }
}
