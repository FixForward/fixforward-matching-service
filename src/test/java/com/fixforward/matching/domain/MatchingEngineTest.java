package com.fixforward.matching.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class MatchingEngineTest {
    private final MatchingEngine engine = new MatchingEngine();
    private final UUID category = UUID.randomUUID();
    private final UUID requestId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();
    private final Instant requestedStart = Instant.parse("2030-01-01T10:00:00Z");
    private final Instant requestedEnd = Instant.parse("2030-01-01T12:00:00Z");
    private final MatchingEngine.RequestSnapshot request = new MatchingEngine.RequestSnapshot(
            requestId, assessmentId, category, List.of("pump repair", "electrical"),
            new MatchingEngine.ServiceLocation("Hyderabad", "Telangana", "500001"),
            requestedStart, requestedEnd);

    @Test
    void returnsVerifiedActiveAvailableSkillAndCategoryMatch() {
        var provider = provider(UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("00000000-0000-0000-0000-000000000011"), "VERIFIED", true);
        var result = engine.evaluate(request, List.of(provider));
        assertEquals("MATCHED", result.outcome());
        assertEquals(1, result.candidates().size());
        assertEquals(provider.providerId(), result.candidates().getFirst().providerId());
    }

    @Test
    void excludesUnverifiedProvider() {
        var provider = provider(UUID.randomUUID(), UUID.randomUUID(), "PENDING", true);
        assertEquals("NO_ELIGIBLE_PROVIDERS", engine.evaluate(request, List.of(provider)).outcome());
    }

    @Test
    void excludesTechnicianMissingOneRequiredSkill() {
        var p = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", false);
        assertEquals("NO_ELIGIBLE_PROVIDERS", engine.evaluate(request, List.of(p)).outcome());
    }

    @Test
    void requiresExactProductCategoryId() {
        var p = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true);
        var wrongCategory = copy(p, Set.of(UUID.randomUUID()), p.serviceAreas(), p.technicians(), p.feedback());
        assertNoMatch(wrongCategory);
    }

    @Test
    void matchesRequiredSkillsAfterTrimmingAndIgnoringCase() {
        var p = copy(provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true),
                Set.of(category),
                List.of(new MatchingEngine.ServiceArea(" Hyderabad ", "TELANGANA", "500001", true)),
                List.of(new MatchingEngine.TechnicianSnapshot(UUID.randomUUID(), true, true,
                        List.of(new MatchingEngine.Skill(" PUMP REPAIR ", MatchingEngine.Expertise.EXPERT, 5),
                                new MatchingEngine.Skill(" Electrical ", MatchingEngine.Expertise.ADVANCED, 3)))),
                null);
        assertEquals("MATCHED", engine.evaluate(request, List.of(p)).outcome());
    }

    @Test
    void ignoresNullAndBlankSkillEntriesAndRejectsIncompleteRequiredSkillInput() {
        var base = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true);
        var invalidSkills = copy(base, Set.of(category), base.serviceAreas(),
                List.of(new MatchingEngine.TechnicianSnapshot(UUID.randomUUID(), true, true,
                        List.of(new MatchingEngine.Skill(null, MatchingEngine.Expertise.EXPERT, 4),
                                new MatchingEngine.Skill("  ", MatchingEngine.Expertise.EXPERT, 4)))), null);
        assertNoMatch(invalidSkills);

        var missingRequiredSkill = new MatchingEngine.RequestSnapshot(requestId, assessmentId, category,
                java.util.Arrays.asList(" ", null), request.location(), requestedStart, requestedEnd);
        assertThrows(IllegalArgumentException.class,
                () -> engine.evaluate(missingRequiredSkill, List.of(base)));
    }

    @Test
    void rejectsMissingAndDifferentServiceLocation() {
        var base = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true);
        var otherCity = copy(base, Set.of(category),
                List.of(new MatchingEngine.ServiceArea("Secunderabad", "Telangana", "500001", true)),
                base.technicians(), null);
        assertNoMatch(otherCity);

        var missingCity = new MatchingEngine.RequestSnapshot(requestId, assessmentId, category,
                request.requiredSkills(), new MatchingEngine.ServiceLocation(null, "Telangana", "500001"),
                requestedStart, requestedEnd);
        assertEquals("NO_ELIGIBLE_PROVIDERS", engine.evaluate(missingCity, List.of(base)).outcome());
    }

    @Test
    void missingProductCategoryFailsClosed() {
        var missingCategory = new MatchingEngine.RequestSnapshot(requestId, assessmentId, null,
                request.requiredSkills(), request.location(), requestedStart, requestedEnd);
        assertThrows(NullPointerException.class,
                () -> engine.evaluate(missingCategory, List.of(provider(
                        UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true))));
    }

    @Test
    void requiresAValidRequestedAppointmentWindow() {
        var provider = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true);
        var missingStart = new MatchingEngine.RequestSnapshot(requestId, assessmentId, category,
                request.requiredSkills(), request.location(), null, requestedEnd);
        var invalidWindow = new MatchingEngine.RequestSnapshot(requestId, assessmentId, category,
                request.requiredSkills(), request.location(), requestedEnd, requestedStart);
        assertThrows(NullPointerException.class, () -> engine.evaluate(missingStart, List.of(provider)));
        assertThrows(IllegalArgumentException.class, () -> engine.evaluate(invalidWindow, List.of(provider)));
    }

    @Test
    void rejectsPostalSpecificAreaWhenRequestPostalCodeIsDifferentOrMissing() {
        var base = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true);
        var postalSpecific = copy(base, Set.of(category),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", "500002", true)),
                base.technicians(), null);
        assertNoMatch(postalSpecific);

        var requestWithoutPostalCode = new MatchingEngine.RequestSnapshot(requestId, assessmentId, category,
                List.of("pump repair", "electrical"),
                new MatchingEngine.ServiceLocation("Hyderabad", "Telangana", null),
                requestedStart, requestedEnd);
        assertEquals("NO_ELIGIBLE_PROVIDERS", engine.evaluate(requestWithoutPostalCode,
                List.of(provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true))).outcome());
    }

    @Test
    void cityWideAreaMatchesAnyPostalCodeAndInactiveAreaDoesNotMatch() {
        var base = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true);
        var cityWide = copy(base, Set.of(category),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", " ", true)),
                base.technicians(), null);
        assertEquals("MATCHED", engine.evaluate(request, List.of(cityWide)).outcome());

        var inactive = copy(base, Set.of(category),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", "500001", false)),
                base.technicians(), null);
        assertNoMatch(inactive);
    }

    @Test
    void excludesUnavailableAndInactiveTechnicians() {
        var base = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true);
        var unavailable = copy(base, Set.of(category), base.serviceAreas(),
                List.of(new MatchingEngine.TechnicianSnapshot(UUID.randomUUID(), true, false,
                        base.technicians().getFirst().skills())), null);
        assertNoMatch(unavailable);

        var inactive = copy(base, Set.of(category), base.serviceAreas(),
                List.of(new MatchingEngine.TechnicianSnapshot(UUID.randomUUID(), false, true,
                        base.technicians().getFirst().skills())), null);
        assertNoMatch(inactive);
    }

    @Test
    void rejectsRejectedInactiveAndMissingVerificationData() {
        var base = provider(UUID.randomUUID(), UUID.randomUUID(), "VERIFIED", true);
        assertNoMatch(copy(base, Set.of(category), base.serviceAreas(), base.technicians(), null,
                "REJECTED", true));
        assertNoMatch(copy(base, Set.of(category), base.serviceAreas(), base.technicians(), null,
                null, true));
        assertNoMatch(copy(base, Set.of(category), base.serviceAreas(), base.technicians(), null,
                "VERIFIED", false));
    }

    @Test
    void rankingUsesExpertiseThenExperienceThenExactPostalAndOptionalFeedback() {
        var highExpertiseLowExperience = providerWith(UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("00000000-0000-0000-0000-000000000011"),
                List.of(new MatchingEngine.Skill("pump repair", MatchingEngine.Expertise.EXPERT, 1),
                        new MatchingEngine.Skill("electrical", MatchingEngine.Expertise.EXPERT, 1)),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", "500001", true)), null);
        var moreExperience = providerWith(UUID.fromString("00000000-0000-0000-0000-000000000002"),
                UUID.fromString("00000000-0000-0000-0000-000000000022"),
                List.of(new MatchingEngine.Skill("pump repair", MatchingEngine.Expertise.EXPERT, 5),
                        new MatchingEngine.Skill("electrical", MatchingEngine.Expertise.EXPERT, 5)),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", null, true)), null);
        var exactPostal = providerWith(UUID.fromString("00000000-0000-0000-0000-000000000003"),
                UUID.fromString("00000000-0000-0000-0000-000000000033"),
                highExpertiseLowExperience.technicians().getFirst().skills(),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", null, true)), null);
        var rated = providerWith(UUID.fromString("00000000-0000-0000-0000-000000000004"),
                UUID.fromString("00000000-0000-0000-0000-000000000044"),
                highExpertiseLowExperience.technicians().getFirst().skills(),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", null, true)),
                new MatchingEngine.Feedback(4.8, 12));
        var lowerExpertiseMoreExperience = providerWith(UUID.fromString("00000000-0000-0000-0000-000000000005"),
                UUID.fromString("00000000-0000-0000-0000-000000000055"),
                List.of(new MatchingEngine.Skill("pump repair", MatchingEngine.Expertise.ADVANCED, 20),
                        new MatchingEngine.Skill("electrical", MatchingEngine.Expertise.ADVANCED, 20)),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", "500001", true)), null);

        var result = engine.evaluate(request, List.of(rated, exactPostal, moreExperience,
                lowerExpertiseMoreExperience, highExpertiseLowExperience));
        assertEquals(List.of(moreExperience.providerId(), highExpertiseLowExperience.providerId(),
                        rated.providerId(), exactPostal.providerId(), lowerExpertiseMoreExperience.providerId()),
                result.candidates().stream().map(MatchingEngine.RankedCandidate::providerId).toList());
    }

    @Test
    void rankingIsDeterministicWithUuidTieBreaker() {
        var second = provider(UUID.fromString("00000000-0000-0000-0000-000000000002"),
                UUID.fromString("00000000-0000-0000-0000-000000000022"), "VERIFIED", true);
        var first = provider(UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("00000000-0000-0000-0000-000000000011"), "VERIFIED", true);
        var result = engine.evaluate(request, List.of(second, first));
        assertEquals(first.providerId(), result.candidates().getFirst().providerId());
    }

    private MatchingEngine.ProviderSnapshot provider(UUID providerId, UUID technicianId,
                                                       String verification, boolean completeSkills) {
        var skills = completeSkills
                ? List.of(new MatchingEngine.Skill("pump repair", MatchingEngine.Expertise.EXPERT, 5),
                          new MatchingEngine.Skill("electrical", MatchingEngine.Expertise.ADVANCED, 3))
                : List.of(new MatchingEngine.Skill("pump repair", MatchingEngine.Expertise.EXPERT, 5));
        return new MatchingEngine.ProviderSnapshot(providerId, "Test Provider", true, verification,
                Set.of(category), List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", "500001", true)),
                List.of(new MatchingEngine.TechnicianSnapshot(technicianId, true, true, skills)), null);
    }

    private MatchingEngine.ProviderSnapshot providerWith(UUID providerId, UUID technicianId,
            List<MatchingEngine.Skill> skills, List<MatchingEngine.ServiceArea> areas,
            MatchingEngine.Feedback feedback) {
        return new MatchingEngine.ProviderSnapshot(providerId, "Test Provider", true, "VERIFIED",
                Set.of(category), areas,
                List.of(new MatchingEngine.TechnicianSnapshot(technicianId, true, true, skills)), feedback);
    }

    private MatchingEngine.ProviderSnapshot copy(MatchingEngine.ProviderSnapshot original,
            Set<UUID> categories, List<MatchingEngine.ServiceArea> areas,
            List<MatchingEngine.TechnicianSnapshot> technicians, MatchingEngine.Feedback feedback) {
        return copy(original, categories, areas, technicians, feedback,
                original.verificationStatus(), original.active());
    }

    private MatchingEngine.ProviderSnapshot copy(MatchingEngine.ProviderSnapshot original,
            Set<UUID> categories, List<MatchingEngine.ServiceArea> areas,
            List<MatchingEngine.TechnicianSnapshot> technicians, MatchingEngine.Feedback feedback,
            String verification, boolean active) {
        return new MatchingEngine.ProviderSnapshot(original.providerId(), original.providerName(), active,
                verification, categories, areas, technicians, feedback);
    }

    private void assertNoMatch(MatchingEngine.ProviderSnapshot provider) {
        assertEquals("NO_ELIGIBLE_PROVIDERS", engine.evaluate(request, List.of(provider)).outcome());
    }
}
