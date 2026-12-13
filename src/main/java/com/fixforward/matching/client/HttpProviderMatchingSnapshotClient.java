package com.fixforward.matching.client;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Reads provider-owned matching snapshots through the Provider Service API. */
@Component
public class HttpProviderMatchingSnapshotClient implements ProviderMatchingSnapshotClient {

    private static final ParameterizedTypeReference<List<ProviderMatchingSnapshot>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public HttpProviderMatchingSnapshotClient(
            RestClient providerRestClient,
            @Value("${matching.clients.provider.base-url}") String providerBaseUrl) {
        this.restClient = providerRestClient.mutate().baseUrl(providerBaseUrl).build();
    }

    @Override
    public List<ProviderMatchingSnapshot> getCandidates(
            UUID productCategoryId, String city, String state, String postalCode,
            Instant requestedAppointmentStart, Instant requestedAppointmentEnd) {
        try {
            return restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder.path("/internal/v1/matching/providers")
                                .queryParam("productCategoryId", productCategoryId)
                                .queryParam("city", city)
                                .queryParam("state", state)
                                .queryParam("requestedAppointmentStart", requestedAppointmentStart)
                                .queryParam("requestedAppointmentEnd", requestedAppointmentEnd);
                        if (postalCode != null && !postalCode.isBlank()) {
                            builder.queryParam("postalCode", postalCode);
                        }
                        return builder.build();
                    })
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        throw new ProviderSnapshotException(response.getStatusCode(),
                                "Provider Service returned HTTP " + response.getStatusCode().value());
                    })
                    .body(RESPONSE_TYPE);
        } catch (ProviderSnapshotException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ProviderSnapshotException(null,
                    "Unable to retrieve provider matching snapshots.", exception);
        }
    }
}
