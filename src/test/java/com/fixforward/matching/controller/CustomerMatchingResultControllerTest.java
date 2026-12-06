package com.fixforward.matching.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.UUID;

import com.fixforward.matching.dto.MatchingResultResponse;
import com.fixforward.matching.service.CustomerMatchingResultService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

class CustomerMatchingResultControllerTest {

    private final CustomerMatchingResultService service = mock(CustomerMatchingResultService.class);
    private final CustomerMatchingResultController controller =
            new CustomerMatchingResultController(service);

    @Test
    void derivesCustomerOwnerOnlyFromVerifiedJwtUserIdClaim() {
        UUID repairRequestId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject("customer@example.test")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("userId", customerId.toString())
                .build();
        MatchingResultResponse expected = new MatchingResultResponse(
                repairRequestId, UUID.randomUUID(), "MATCHED", 1, Instant.now(),
                new com.fasterxml.jackson.databind.ObjectMapper().createObjectNode());

        when(service.getResult(repairRequestId, customerId)).thenReturn(expected);

        var response = controller.getMatchingResult(repairRequestId, jwt);

        assertEquals(expected, response);
        verify(service).getResult(repairRequestId, customerId);
    }

    @Test
    void rejectsTokenWithoutUserIdClaim() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject("customer@example.test")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.getMatchingResult(UUID.randomUUID(), jwt));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsMalformedUserIdClaim() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject("customer@example.test")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("userId", "not-a-uuid")
                .build();

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.getMatchingResult(UUID.randomUUID(), jwt));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verifyNoInteractions(service);
    }
}
