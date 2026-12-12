package com.fixforward.matching.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fixforward.matching.service.ProviderMatchingInboxService;\nimport com.fixforward.matching.client.ProviderIdentityClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

class ProviderMatchingInboxControllerTest {
    private final ProviderMatchingInboxService service = mock(ProviderMatchingInboxService.class);
    private final ProviderMatchingInboxController controller = new ProviderMatchingInboxController(service);

    @Test
    void resolvesProviderIdOnlyFromSignedTokenClaim() {
        UUID providerId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("provider-token").header("alg", "HS256")
                .subject("provider@example.test").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("roles", List.of("ROLE_PROVIDER"))
                .claim("providerId", providerId.toString()).build();
        when(service.getInbox(providerId)).thenReturn(List.of());

        assertEquals(List.of(), controller.getInbox(jwt));
        verify(service).getInbox(providerId);
    }

    @Test
    void rejectsTokenWithoutLinkedProviderId() {
        Jwt jwt = Jwt.withTokenValue("provider-token").header("alg", "HS256")
                .subject("provider@example.test").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("roles", List.of("ROLE_PROVIDER")).build();
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> controller.getInbox(jwt));
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsCustomerToken() {
        Jwt jwt = Jwt.withTokenValue("customer-token").header("alg", "HS256")
                .subject("customer@example.test").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("roles", List.of("ROLE_CUSTOMER"))
                .claim("providerId", UUID.randomUUID().toString()).build();
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> controller.getInbox(jwt));
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verifyNoInteractions(service);
    }
}
