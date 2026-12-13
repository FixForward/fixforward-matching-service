package com.fixforward.matching.client;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Provider Service-owned candidate snapshot. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProviderMatchingSnapshot(
        UUID providerId,
        String providerName,
        boolean active,
        String verificationStatus,
        List<UUID> supportedProductCategoryIds,
        List<ServiceArea> serviceAreas,
        List<Technician> technicians,
        Feedback feedback) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ServiceArea(String city, String state, String postalCode, boolean active) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Skill(String name, String expertiseLevel, int yearsExperience) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Technician(
            UUID technicianId,
            boolean active,
            List<Skill> skills,
            boolean available,
            Instant requestedAppointmentStart,
            Instant requestedAppointmentEnd,
            String timezone) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Feedback(Double averageRating, Integer reviewCount) {}
}
