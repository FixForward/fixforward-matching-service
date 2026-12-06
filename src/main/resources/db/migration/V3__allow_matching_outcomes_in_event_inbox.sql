ALTER TABLE matching_event_inbox
    DROP CONSTRAINT ck_matching_event_inbox_status;

ALTER TABLE matching_event_inbox
    ADD CONSTRAINT ck_matching_event_inbox_status
    CHECK (processing_status IN ('SNAPSHOT_VALIDATED', 'MATCHED', 'NO_ELIGIBLE_PROVIDERS'));
