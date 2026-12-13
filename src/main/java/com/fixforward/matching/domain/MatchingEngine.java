package com.fixforward.matching.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/** Pure deterministic eligibility and ranking logic. No AI or network calls belong here. */
@Component
public class MatchingEngine {
    public static final int RANKING_VERSION = 1;

    public enum Expertise {
        BEGINNER(1), INTERMEDIATE(2), ADVANCED(3), EXPERT(4);
        private final int rank;
        Expertise(int rank) { this.rank = rank; }
        public int rank() { return rank; }
    }

    public record ServiceLocation(String city, String state, String postalCode) {}
    public record RequestSnapshot(UUID repairRequestId, UUID assessmentId, UUID productCategoryId,
                                  List<String> requiredSkills, ServiceLocation location,
                                  Instant requestedAppointmentStart, Instant requestedAppointmentEnd) {}
    public record Skill(String name, Expertise expertiseLevel, int yearsExperience) {}
    public record ServiceArea(String city, String state, String postalCode, boolean active) {}
    public record Feedback(double averageRating, int reviewCount) {}
    public record TechnicianSnapshot(UUID technicianId, boolean active, boolean available,
                                      List<Skill> skills) {}
    public record ProviderSnapshot(UUID providerId, String providerName, boolean active,
                                   String verificationStatus, Set<UUID> supportedProductCategoryIds,
                                   List<ServiceArea> serviceAreas, List<TechnicianSnapshot> technicians,
                                   Feedback feedback) {}
    public record RankedCandidate(UUID providerId, String providerName, UUID technicianId,
                                   int minimumSkillExpertise, int totalYearsExperience,
                                   boolean exactPostalCodeMatch, Double averageRating, Integer reviewCount) {}
    public record Evaluation(UUID repairRequestId, UUID assessmentId, String outcome,
                             int rankingVersion, List<RankedCandidate> candidates) {}

    private static final Comparator<RankedCandidate> ORDER = Comparator
            .comparingInt(RankedCandidate::minimumSkillExpertise).reversed()
            .thenComparing(Comparator.comparingInt(RankedCandidate::totalYearsExperience).reversed())
            .thenComparing(RankedCandidate::exactPostalCodeMatch, Comparator.reverseOrder())
            .thenComparing(c -> c.averageRating() != null, Comparator.reverseOrder())
            .thenComparing(c -> c.averageRating() == null ? 0.0 : c.averageRating(), Comparator.reverseOrder())
            .thenComparing(c -> c.reviewCount() == null ? 0 : c.reviewCount(), Comparator.reverseOrder())
            .thenComparing(c -> c.providerId().toString())
            .thenComparing(c -> c.technicianId().toString());

    public Evaluation evaluate(RequestSnapshot request, List<ProviderSnapshot> providers) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(request.repairRequestId(), "repairRequestId");
        Objects.requireNonNull(request.assessmentId(), "assessmentId");
        Objects.requireNonNull(request.productCategoryId(), "productCategoryId");
        Objects.requireNonNull(request.location(), "location");
        Objects.requireNonNull(request.requestedAppointmentStart(), "requestedAppointmentStart");
        Objects.requireNonNull(request.requestedAppointmentEnd(), "requestedAppointmentEnd");
        if (!request.requestedAppointmentEnd().isAfter(request.requestedAppointmentStart())) {
            throw new IllegalArgumentException("requestedAppointmentEnd must be after requestedAppointmentStart");
        }
        if (request.requiredSkills() == null || request.requiredSkills().isEmpty()) {
            throw new IllegalArgumentException("At least one required skill is required");
        }
        if (providers == null) throw new IllegalArgumentException("Provider snapshot list is required");

        List<String> required = request.requiredSkills().stream()
                .filter(Objects::nonNull).map(MatchingEngine::normalise)
                .filter(s -> !s.isBlank()).distinct().sorted().toList();
        if (required.isEmpty()) throw new IllegalArgumentException("Required skills cannot be blank");

        List<RankedCandidate> candidates = new ArrayList<>();
        for (ProviderSnapshot provider : providers) {
            if (!eligibleProvider(provider, request)) continue;
            boolean exactPostal = hasMatchingArea(provider.serviceAreas(), request.location(), true);
            for (TechnicianSnapshot technician : safe(provider.technicians())) {
                if (technician == null || !technician.active() || !technician.available()) continue;
                List<Skill> matched = matchingSkills(technician.skills(), required);
                if (matched.size() != required.size()) continue;
                int minExpertise = matched.stream().mapToInt(s -> s.expertiseLevel().rank()).min().orElse(0);
                int years = matched.stream().mapToInt(Skill::yearsExperience).sum();
                Feedback feedback = provider.feedback();
                candidates.add(new RankedCandidate(provider.providerId(), provider.providerName(),
                        technician.technicianId(), minExpertise, years, exactPostal,
                        feedback == null ? null : feedback.averageRating(),
                        feedback == null ? null : feedback.reviewCount()));
            }
        }
        candidates.sort(ORDER);
        return new Evaluation(request.repairRequestId(), request.assessmentId(),
                candidates.isEmpty() ? "NO_ELIGIBLE_PROVIDERS" : "MATCHED",
                RANKING_VERSION, List.copyOf(candidates));
    }

    private boolean eligibleProvider(ProviderSnapshot provider, RequestSnapshot request) {
        return provider != null && provider.providerId() != null && provider.active()
                && "VERIFIED".equalsIgnoreCase(provider.verificationStatus())
                && provider.supportedProductCategoryIds() != null
                && provider.supportedProductCategoryIds().contains(request.productCategoryId())
                && hasMatchingArea(provider.serviceAreas(), request.location(), false);
    }

    private boolean hasMatchingArea(List<ServiceArea> areas, ServiceLocation location, boolean exactPostal) {
        return safe(areas).stream().filter(Objects::nonNull).anyMatch(area ->
                area.active() && same(area.city(), location.city()) && same(area.state(), location.state())
                && (area.postalCode() == null || area.postalCode().isBlank()
                        || same(area.postalCode(), location.postalCode()))
                && (!exactPostal || (area.postalCode() != null
                        && !area.postalCode().isBlank()
                        && same(area.postalCode(), location.postalCode()))));
    }

    private List<Skill> matchingSkills(List<Skill> skills, List<String> required) {
        var byName = safe(skills).stream().filter(Objects::nonNull)
                .filter(s -> s.name() != null && s.expertiseLevel() != null)
                .collect(Collectors.toMap(s -> normalise(s.name()), s -> s, (a, b) ->
                        a.yearsExperience() >= b.yearsExperience() ? a : b));
        List<Skill> result = new ArrayList<>();
        for (String name : required) {
            Skill skill = byName.get(name);
            if (skill == null) return List.of();
            result.add(skill);
        }
        return result;
    }

    private static String normalise(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
    private static boolean same(String a, String b) { return a != null && b != null && normalise(a).equals(normalise(b)); }
    private static <T> List<T> safe(List<T> values) { return values == null ? List.of() : values; }
}
