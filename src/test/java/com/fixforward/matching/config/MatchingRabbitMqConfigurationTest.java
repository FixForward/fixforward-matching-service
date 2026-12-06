package com.fixforward.matching.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.http.HttpStatus;

import com.fixforward.matching.client.RepairRequestSnapshotException;

class MatchingRabbitMqConfigurationTest {

    private final RetryPolicy retryPolicy =
            new MatchingRabbitMqConfiguration().matchingEventRetryPolicy();

    @Test
    void retriesTransientUpstreamFailures() {
        assertTrue(retryPolicy.shouldRetry(new RepairRequestSnapshotException(
                HttpStatus.SERVICE_UNAVAILABLE, "upstream unavailable")));
        assertTrue(retryPolicy.shouldRetry(new RepairRequestSnapshotException(
                HttpStatus.TOO_MANY_REQUESTS, "rate limited")));
    }

    @Test
    void doesNotRetryClientErrorsOrInvalidEvents() {
        assertFalse(retryPolicy.shouldRetry(new RepairRequestSnapshotException(
                HttpStatus.CONFLICT, "request not ready")));
        assertFalse(retryPolicy.shouldRetry(new RepairRequestSnapshotException(
                HttpStatus.NOT_FOUND, "request missing")));
        assertFalse(retryPolicy.shouldRetry(new IllegalArgumentException(
                "unsupported event schema")));
    }
}
