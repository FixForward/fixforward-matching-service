package com.fixforward.matching.client;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class DocumentProviderPreviewClient {
    private final RestClient restClient;

    public DocumentProviderPreviewClient(RestClient documentRestClient) {
        this.restClient = documentRestClient;
    }

    public ProviderDocumentPreview getPreview(UUID documentId) {
        if (documentId == null) throw new IllegalArgumentException("documentId is required");
        ProviderDocumentPreview preview = restClient.get()
                .uri("/internal/v1/documents/{documentId}/provider-preview", documentId)
                .retrieve()
                .body(ProviderDocumentPreview.class);
        if (preview == null || !documentId.equals(preview.documentId())
                || preview.previewUrl() == null || preview.expiresAt() == null) {
            throw new IllegalStateException("Document Service returned an invalid provider preview");
        }
        return preview;
    }
}
