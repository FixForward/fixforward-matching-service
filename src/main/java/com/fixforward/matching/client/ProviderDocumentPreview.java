package com.fixforward.matching.client;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Five-minute provider preview URL for an eligible repair attachment. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProviderDocumentPreview(
        UUID documentId,
        String documentType,
        String originalFileName,
        String contentType,
        Long fileSize,
        String previewUrl,
        Instant expiresAt) {
}
