package com.fixforward.matching.client;

import org.springframework.http.HttpStatusCode;

/** Provider API failure with retry classification retained for RabbitMQ delivery policy. */
public class ProviderSnapshotException extends RuntimeException {
    private final HttpStatusCode statusCode;

    public ProviderSnapshotException(HttpStatusCode statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public ProviderSnapshotException(HttpStatusCode statusCode, String message, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public HttpStatusCode getStatusCode() { return statusCode; }

    public boolean isRetryable() {
        return statusCode == null || statusCode.is5xxServerError() || statusCode.value() == 429;
    }
}
