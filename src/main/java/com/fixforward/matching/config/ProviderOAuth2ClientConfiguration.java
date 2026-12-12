package com.fixforward.matching.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.web.client.RestClient;

/** Creates separate authenticated HTTP clients for the internal service APIs. */
@Configuration
public class ProviderOAuth2ClientConfiguration {

    @Bean
    RestClient providerRestClient(
            RestClient.Builder builder,
            OAuth2AuthorizedClientManager authorizedClientManager,
            @Value("${matching.clients.provider.base-url}") String baseUrl,
            @Value("${matching.clients.oauth2.registration-id:matching-service}") String registrationId) {
        return builder.baseUrl(baseUrl).requestInterceptor((request, body, execution) -> {
            var authorizedClient = authorizedClientManager.authorize(
                    OAuth2AuthorizeRequest.withClientRegistrationId(registrationId)
                            .principal("fixforward-matching-service")
                            .build());
            if (authorizedClient == null || authorizedClient.getAccessToken() == null) {
                throw new IllegalStateException(
                        "Unable to obtain the Matching Service client-credentials access token.");
            }
            request.getHeaders().setBearerAuth(authorizedClient.getAccessToken().getTokenValue());
            return execution.execute(request, body);
        }).build();
    }
    @Bean
    RestClient productRestClient(
            RestClient.Builder builder,
            OAuth2AuthorizedClientManager authorizedClientManager,
            @Value("${matching.clients.product.base-url}") String baseUrl,
            @Value("${matching.clients.oauth2.registration-id:matching-service}") String registrationId) {
        return builder.baseUrl(baseUrl).requestInterceptor((request, body, execution) -> {
            var authorizedClient = authorizedClientManager.authorize(
                    OAuth2AuthorizeRequest.withClientRegistrationId(registrationId)
                            .principal("fixforward-matching-service")
                            .build());
            if (authorizedClient == null || authorizedClient.getAccessToken() == null) {
                throw new IllegalStateException(
                        "Unable to obtain the Matching Service client-credentials access token.");
            }
            request.getHeaders().setBearerAuth(authorizedClient.getAccessToken().getTokenValue());
            return execution.execute(request, body);
        }).build();
    }

    @Bean
    RestClient documentRestClient(
            RestClient.Builder builder,
            OAuth2AuthorizedClientManager authorizedClientManager,
            @Value("${matching.clients.document.base-url}") String baseUrl,
            @Value("${matching.clients.oauth2.registration-id:matching-service}") String registrationId) {
        return builder.baseUrl(baseUrl).requestInterceptor((request, body, execution) -> {
            var authorizedClient = authorizedClientManager.authorize(
                    OAuth2AuthorizeRequest.withClientRegistrationId(registrationId)
                            .principal("fixforward-matching-service")
                            .build());
            if (authorizedClient == null || authorizedClient.getAccessToken() == null) {
                throw new IllegalStateException(
                        "Unable to obtain the Matching Service client-credentials access token.");
            }
            request.getHeaders().setBearerAuth(authorizedClient.getAccessToken().getTokenValue());
            return execution.execute(request, body);
        }).build();
    }

    @Bean
    RestClient aiRestClient(
            RestClient.Builder builder,
            OAuth2AuthorizedClientManager authorizedClientManager,
            @Value("${matching.clients.ai.base-url}") String baseUrl,
            @Value("${matching.clients.oauth2.registration-id:matching-service}") String registrationId) {
        return builder.baseUrl(baseUrl).requestInterceptor((request, body, execution) -> {
            var authorizedClient = authorizedClientManager.authorize(
                    OAuth2AuthorizeRequest.withClientRegistrationId(registrationId)
                            .principal("fixforward-matching-service")
                            .build());
            if (authorizedClient == null || authorizedClient.getAccessToken() == null) {
                throw new IllegalStateException(
                        "Unable to obtain the Matching Service client-credentials access token.");
            }
            request.getHeaders().setBearerAuth(authorizedClient.getAccessToken().getTokenValue());
            return execution.execute(request, body);
        }).build();
    }

}
