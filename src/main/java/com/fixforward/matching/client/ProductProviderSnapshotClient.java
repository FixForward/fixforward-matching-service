package com.fixforward.matching.client;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Calls Product Service's matching.read-protected provider product snapshot endpoint. */
@Component
public class ProductProviderSnapshotClient {
    private final RestClient restClient;

    public ProductProviderSnapshotClient(@Qualifier("productRestClient") RestClient productRestClient) {
        this.restClient = productRestClient;
    }

    public ProviderProductSnapshot getSnapshot(UUID productId) {
        if (productId == null) throw new IllegalArgumentException("productId is required");
        try {
            ProviderProductSnapshot snapshot = restClient.get()
                    .uri("/internal/v1/products/{productId}/provider-snapshot", productId)
                    .retrieve()
                    .body(ProviderProductSnapshot.class);
            if (snapshot == null || !productId.equals(snapshot.productId())) {
                throw new IllegalStateException("Product Service returned an empty or mismatched provider snapshot");
            }
            return snapshot;
        } catch (RestClientException exception) {
            throw new IllegalStateException("Unable to retrieve provider-safe product details", exception);
        }
    }
}
