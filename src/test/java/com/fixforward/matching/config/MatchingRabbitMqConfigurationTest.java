package com.fixforward.matching.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fixforward.matching.client.ProviderSnapshotException;
import com.fixforward.matching.client.RepairRequestSnapshotException;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.http.HttpStatus;

class MatchingRabbitMqConfigurationTest {
    private final RetryPolicy retryPolicy =
            new MatchingRabbitMqConfiguration().matchingEventRetryPolicy();

    @Test
    void retriesTransientRepairRequestAndProviderFailures() {
        assertTrue(retryPolicy.shouldRetry(new RepairRequestSnapshotException(
                HttpStatus.SERVICE_UNAVAILABLE, "repair request unavailable")));
        assertTrue(retryPolicy.shouldRetry(new ProviderSnapshotException(
                HttpStatus.TOO_MANY_REQUESTS, "provider rate limited")));
        assertTrue(retryPolicy.shouldRetry(new ProviderSnapshotException(
                null, "provider connection failed")));
    }

    @Test
    void doesNotRetryClientErrorsOrInvalidEvents() {
        assertFalse(retryPolicy.shouldRetry(new RepairRequestSnapshotException(
                HttpStatus.CONFLICT, "request not ready")));
        assertFalse(retryPolicy.shouldRetry(new ProviderSnapshotException(
                HttpStatus.NOT_FOUND, "provider endpoint missing")));
        assertFalse(retryPolicy.shouldRetry(new IllegalArgumentException(
                "unsupported event schema")));
    }
}
