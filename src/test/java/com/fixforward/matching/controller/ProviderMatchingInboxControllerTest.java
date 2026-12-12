package com.fixforward.matching.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fixforward.matching.client.ProviderIdentityClient;
import com.fixforward.matching.service.ProviderMatchingInboxService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

class ProviderMatchingInboxControllerTest {
    private final ProviderMatchingInboxService service = mock(ProviderMatchingInboxService.class);
    private final ProviderIdentityClient identityClient = mock(ProviderIdentityClient.class);
    private final ProviderMatchingInboxController controller =
            new ProviderMatchingInboxController(service, identityClient);

    @Test
    void resolvesProviderProfileFromProviderServiceUsingAuthenticatedToken() {
        UUID providerId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("provider-token").header("alg", "RS256")
                .subject("provider@example.test").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("roles", List.of("ROLE_PROVIDER")).build();
        when(identityClient.getProviderId("provider-token")).thenReturn(providerId);
        when(service.getInbox(providerId)).thenReturn(List.of());

        assertEquals(List.of(), controller.getInbox(jwt));
        verify(identityClient).getProviderId("provider-token");
        verify(service).getInbox(providerId);
    }

    @Test
    void rejectsCustomerTokenBeforeResolvingProviderIdentity() {
        Jwt jwt = Jwt.withTokenValue("customer-token").header("alg", "RS256")
                .subject("customer@example.test").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("roles", List.of("ROLE_CUSTOMER")).build();
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> controller.getInbox(jwt));
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verifyNoInteractions(identityClient, service);
    }

    @Test
    void rejectsMissingAuthentication() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> controller.getInbox(null));
        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verifyNoInteractions(identityClient, service);
    }
}
