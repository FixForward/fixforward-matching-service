package com.fixforward.matching.controller;

import java.util.UUID;

import com.fixforward.matching.dto.MatchingResultResponse;
import com.fixforward.matching.service.CustomerMatchingResultService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Customer-facing read API for the latest persisted matching outcome. */
@RestController
@RequestMapping("/api/v1/matching/repair-requests")
public class CustomerMatchingResultController {
    private final CustomerMatchingResultService resultService;

    public CustomerMatchingResultController(CustomerMatchingResultService resultService) {
        this.resultService = resultService;
    }

    @GetMapping("/{repairRequestId}")
    public MatchingResultResponse getMatchingResult(
            @PathVariable UUID repairRequestId,
            @AuthenticationPrincipal Jwt jwt) {
        if (jwt == null || !(jwt.getClaims().get("userId") instanceof String userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authenticated customer identity is missing");
        }

        try {
            UUID customerId = UUID.fromString(userId);
            return resultService.getResult(repairRequestId, customerId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authenticated token contains an invalid customer identity");
        }
    }
}
