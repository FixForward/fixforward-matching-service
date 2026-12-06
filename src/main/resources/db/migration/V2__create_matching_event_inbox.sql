CREATE TABLE matching_event_inbox (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(120) NOT NULL,
    schema_version INTEGER NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    repair_request_id UUID NOT NULL,
    assessment_id UUID NOT NULL,
    processing_status VARCHAR(32) NOT NULL,
    snapshot_json JSONB NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    validated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_matching_event_inbox_schema_version CHECK (schema_version = 1),
    CONSTRAINT ck_matching_event_inbox_status CHECK (processing_status IN ('SNAPSHOT_VALIDATED'))
);

CREATE INDEX idx_matching_event_inbox_repair_request
    ON matching_event_inbox (repair_request_id, occurred_at DESC);
