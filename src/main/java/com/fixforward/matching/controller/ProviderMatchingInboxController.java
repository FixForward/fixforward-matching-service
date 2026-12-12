package com.fixforward.matching.controller;

import java.util.List;
import java.util.UUID;

import com.fixforward.matching.client.ProviderIdentityClient;
import com.fixforward.matching.dto.ProviderRepairRequestMatchResponse;
import com.fixforward.matching.service.ProviderMatchingInboxService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Provider-only inbox derived from the authenticated account's Provider Service profile. */
@RestController
@RequestMapping("/api/v1/provider/matching/repair-requests")
public class ProviderMatchingInboxController {
    private final ProviderMatchingInboxService inboxService;
    private final ProviderIdentityClient providerIdentityClient;

    public ProviderMatchingInboxController(
            ProviderMatchingInboxService inboxService,
            ProviderIdentityClient providerIdentityClient) {
        this.inboxService = inboxService;
        this.providerIdentityClient = providerIdentityClient;
    }

    @GetMapping
    public List<ProviderRepairRequestMatchResponse> getInbox(
            @AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authenticated provider identity is missing");
        }
        List<String> roles = jwt.getClaimAsStringList("roles");
        if (roles == null || (!roles.contains("ROLE_PROVIDER") && !roles.contains("PROVIDER"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Provider role is required");
        }
        UUID providerId = providerIdentityClient.getProviderId(jwt.getTokenValue());
        return inboxService.getInbox(providerId);
    }
}
