package com.fixforward.matching.client;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Provider-safe repair context returned by Repair Request Service after candidate filtering. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProviderRepairRequestDetails(
        UUID repairRequestId,
        UUID productId,
        UUID productCategoryId,
        UUID assessmentId,
        String faultCategory,
        List<String> requiredSkills,
        ServiceLocation serviceLocation,
        FaultDetails faultDetails,
        List<UUID> attachmentDocumentIds,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ServiceLocation(String city, String state, String postalCode, String country) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FaultDetails(UUID id, String faultDescription, String errorCode, String additionalInformation) {}
}
