CREATE TABLE matching_results (
    id UUID PRIMARY KEY,
    repair_request_id UUID NOT NULL,
    assessment_id UUID NOT NULL,
    outcome VARCHAR(40) NOT NULL,
    ranking_version INTEGER NOT NULL,
    result_json JSONB NOT NULL,
    evaluated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_matching_results_repair_request UNIQUE (repair_request_id),
    CONSTRAINT ck_matching_results_outcome CHECK (outcome IN ('MATCHED', 'NO_ELIGIBLE_PROVIDERS', 'RETRY_PENDING', 'FAILED'))
);
CREATE INDEX idx_matching_results_assessment_id ON matching_results (assessment_id);
CREATE INDEX idx_matching_results_evaluated_at ON matching_results (evaluated_at);
