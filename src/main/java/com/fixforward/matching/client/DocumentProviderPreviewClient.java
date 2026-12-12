package com.fixforward.matching.client;

import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class DocumentProviderPreviewClient {
    private final RestClient restClient;

    public DocumentProviderPreviewClient(@Qualifier("documentRestClient") RestClient documentRestClient) {
        this.restClient = documentRestClient;
    }

    public Optional<ProviderDocumentPreview> getPreview(UUID documentId) {
        if (documentId == null) throw new IllegalArgumentException("documentId is required");
        try {
            ProviderDocumentPreview preview = restClient.get()
                    .uri("/internal/v1/documents/{documentId}/provider-preview", documentId)
                    .retrieve()
                    .body(ProviderDocumentPreview.class);
            if (preview == null || !documentId.equals(preview.documentId())
                    || preview.previewUrl() == null || preview.expiresAt() == null) {
                throw new IllegalStateException("Document Service returned an invalid provider preview");
            }
            return Optional.of(preview);
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            if (status == HttpStatus.NOT_FOUND.value()
                    || status == HttpStatus.FORBIDDEN.value()
                    || status == HttpStatus.CONFLICT.value()) {
                // This attachment is not a completed repair photo/video; it is not a provider preview.
                return Optional.empty();
            }
            throw exception;
        }
    }
}
