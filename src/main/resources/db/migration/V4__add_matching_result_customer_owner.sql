-- Ownership is sourced from the authoritative Repair Request snapshot.
-- Existing historical rows remain NULL and are intentionally not exposed through the customer API.
ALTER TABLE matching_results
    ADD COLUMN customer_id UUID;

CREATE INDEX idx_matching_results_customer_repair_request
    ON matching_results (customer_id, repair_request_id);
