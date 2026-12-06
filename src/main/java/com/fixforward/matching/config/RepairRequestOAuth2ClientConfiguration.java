package com.fixforward.matching.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.web.client.RestClient;

/**
 * Configures service-to-service OAuth2 client credentials for Repair Request calls.
 * Client credentials and token endpoint are supplied only through environment config.
 */
@Configuration
public class RepairRequestOAuth2ClientConfiguration {

    @Bean
    OAuth2AuthorizedClientManager matchingOAuth2AuthorizedClientManager(
            org.springframework.security.oauth2.client.registration.ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService authorizedClientService) {
        return new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                registrations, authorizedClientService);
    }

    @Bean
    RestClient repairRequestRestClient(
            RestClient.Builder builder,
            OAuth2AuthorizedClientManager authorizedClientManager,
            @Value("${matching.clients.repair-request.base-url}") String baseUrl,
            @Value("${matching.clients.oauth2.registration-id:matching-service}") String registrationId) {

        return builder
                .baseUrl(baseUrl)
                .requestInterceptor((request, body, execution) -> {
                    var authorizedClient = authorizedClientManager.authorize(
                            OAuth2AuthorizeRequest.withClientRegistrationId(registrationId)
                                    .principal("fixforward-matching-service")
                                    .build());

                    if (authorizedClient == null || authorizedClient.getAccessToken() == null) {
                        throw new IllegalStateException(
                                "Unable to obtain the Matching Service client-credentials access token.");
                    }

                    request.getHeaders().setBearerAuth(
                            authorizedClient.getAccessToken().getTokenValue());
                    return execution.execute(request, body);
                })
                .build();
    }
}
