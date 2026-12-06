package com.fixforward.matching.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class MatchingEngineTest {
    private final MatchingEngine engine = new MatchingEngine();
    private final UUID category = UUID.randomUUID();
    private final UUID requestId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();
    private final MatchingEngine.RequestSnapshot request = new MatchingEngine.RequestSnapshot(
            requestId, assessmentId, category, List.of("pump repair", "electrical"),
            new MatchingEngine.ServiceLocation("Hyderabad", "Telangana", "500001"));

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
                Set.of(category),
                List.of(new MatchingEngine.ServiceArea("Hyderabad", "Telangana", "500001", true)),
                List.of(new MatchingEngine.TechnicianSnapshot(technicianId, true, true, skills)),
                null);
    }
}