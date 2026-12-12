package com.fixforward.matching.controller;

import java.util.List;
import java.util.UUID;

import com.fixforward.matching.dto.ProviderRepairRequestMatchResponse;
import com.fixforward.matching.service.ProviderMatchingInboxService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Provider-only inbox derived from the authenticated provider's signed Identity claim. */
@RestController
@RequestMapping("/api/v1/provider/matching/repair-requests")
public class ProviderMatchingInboxController {
    private final ProviderMatchingInboxService inboxService;

    public ProviderMatchingInboxController(ProviderMatchingInboxService inboxService) {
        this.inboxService = inboxService;
    }

    @GetMapping
    public List<ProviderRepairRequestMatchResponse> getInbox(
            @AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated provider identity is missing");
        }
        String roleClaim = jwt.getClaimAsStringList("roles") == null
                ? "" : String.join(",", jwt.getClaimAsStringList("roles"));
        if (!roleClaim.contains("ROLE_PROVIDER") && !roleClaim.equals("PROVIDER")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Provider role is required");
        }
        String providerIdClaim = jwt.getClaimAsString("providerId");
        if (providerIdClaim == null || providerIdClaim.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Identity token is not linked to a provider profile");
        }
        try {
            return inboxService.getInbox(UUID.fromString(providerIdClaim));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authenticated token contains an invalid provider identity");
        }
    }
}
