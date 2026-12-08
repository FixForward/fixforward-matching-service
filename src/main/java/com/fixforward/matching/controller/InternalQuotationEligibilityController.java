package com.fixforward.matching.controller;

import java.util.UUID;

import com.fixforward.matching.service.InternalQuotationEligibilityService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Machine-only check that a provider was actually selected for this repair request. */
@RestController
@RequestMapping("/internal/v1/matching/repair-requests")
public class InternalQuotationEligibilityController {
    private final InternalQuotationEligibilityService service;

    public InternalQuotationEligibilityController(InternalQuotationEligibilityService service) {
        this.service = service;
    }

    @GetMapping("/{repairRequestId}/providers/{providerId}")
    public EligibilityResponse isEligible(
            @PathVariable UUID repairRequestId, @PathVariable UUID providerId) {
        if (!service.isEligibleProvider(repairRequestId, providerId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "PROVIDER_NOT_MATCHED_TO_REPAIR_REQUEST");
        }
        return new EligibilityResponse(repairRequestId, providerId, true);
    }

    public record EligibilityResponse(UUID repairRequestId, UUID providerId, boolean eligible) {}
}
