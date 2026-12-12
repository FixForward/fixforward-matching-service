package com.fixforward.matching.client;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Resolves the authenticated provider's profile ID through Provider Service ownership checks. */
@Component
public class ProviderIdentityClient {
    private final RestClient restClient;

    public ProviderIdentityClient(
            RestClient.Builder builder,
            @Value("${matching.clients.provider.base-url}") String providerBaseUrl) {
        this.restClient = builder.baseUrl(providerBaseUrl).build();
    }

    public UUID getProviderId(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Provider access token is required");
        }
        ProviderIdentityResponse response = restClient.get()
                .uri("/api/providers/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(ProviderIdentityResponse.class);
        if (response == null || response.providerId() == null) {
            throw new IllegalStateException("Provider Service did not return a provider profile ID");
        }
        return response.providerId();
    }

    public record ProviderIdentityResponse(UUID providerId) {}
}
