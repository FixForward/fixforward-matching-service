package com.fixforward.matching.client;

import org.springframework.http.HttpStatusCode;

/**
 * Failure while obtaining the authoritative Repair Request matching snapshot.
 * The HTTP status is retained so orchestration can distinguish permanent
 * contract/state failures from retryable upstream failures.
 */
public class RepairRequestSnapshotException extends RuntimeException {
    private final HttpStatusCode statusCode;

    public RepairRequestSnapshotException(HttpStatusCode statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public RepairRequestSnapshotException(HttpStatusCode statusCode, String message, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public HttpStatusCode getStatusCode() {
        return statusCode;
    }

    public boolean isRetryable() {
        return statusCode == null || statusCode.is5xxServerError()
                || statusCode.value() == 429;
    }
}
