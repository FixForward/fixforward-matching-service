package com.fixforward.matching.client;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * Authoritative matching facts returned by Repair Request Service.
 * Keep this transport model independent from the matching engine's domain model.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RepairRequestMatchingSnapshot(
        @NotNull UUID repairRequestId,
        @NotNull UUID customerId,
        @NotBlank String status,
        @NotNull UUID assessmentId,
        @NotNull UUID productId,
        @NotNull UUID productCategoryId,
        @NotBlank String faultCategory,
        @NotEmpty List<@NotBlank String> requiredSkills,
        @NotNull @Valid ServiceLocation serviceLocation,
        int snapshotVersion) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ServiceLocation(
            @NotBlank String city,
            @NotBlank String state,
            String postalCode,
            @NotBlank String country) {
    }
}
