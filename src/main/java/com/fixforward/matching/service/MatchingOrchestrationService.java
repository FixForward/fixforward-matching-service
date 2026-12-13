package com.fixforward.matching.service;

import java.util.List;

import com.fixforward.matching.client.ProviderMatchingSnapshot;
import com.fixforward.matching.client.ProviderMatchingSnapshotClient;
import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.domain.MatchingEngine;
import org.springframework.stereotype.Service;

/**
 * Performs remote provider discovery and deterministic evaluation.
 * Persistence is deliberately delegated so no database transaction spans HTTP calls.
 */
@Service
public class MatchingOrchestrationService {
    private final ProviderMatchingSnapshotClient providerClient;
    private final MatchingEngine matchingEngine;

    public MatchingOrchestrationService(
            ProviderMatchingSnapshotClient providerClient,
            MatchingEngine matchingEngine) {
        this.providerClient = providerClient;
        this.matchingEngine = matchingEngine;
    }

    public MatchingEngine.Evaluation evaluate(RepairRequestMatchingSnapshot request) {
        List<ProviderMatchingSnapshot> providerSnapshots = providerClient.getCandidates(
                request.productCategoryId(), request.serviceLocation().city(),
                request.serviceLocation().state(), request.serviceLocation().postalCode(),
                request.requestedAppointmentStart(), request.requestedAppointmentEnd());
        List<MatchingEngine.ProviderSnapshot> providers = providerSnapshots == null
                ? List.of() : providerSnapshots.stream().map(this::toDomain).toList();

        MatchingEngine.RequestSnapshot requestSnapshot = new MatchingEngine.RequestSnapshot(
                request.repairRequestId(), request.assessmentId(), request.productCategoryId(),
                request.requiredSkills(), new MatchingEngine.ServiceLocation(
                        request.serviceLocation().city(), request.serviceLocation().state(),
                        request.serviceLocation().postalCode()), request.requestedAppointmentStart(),
                request.requestedAppointmentEnd());

        return matchingEngine.evaluate(requestSnapshot, providers);
    }

    private MatchingEngine.ProviderSnapshot toDomain(ProviderMatchingSnapshot provider) {
        return new MatchingEngine.ProviderSnapshot(
                provider.providerId(), provider.providerName(), provider.active(),
                provider.verificationStatus(),
                provider.supportedProductCategoryIds() == null
                        ? java.util.Set.of() : java.util.Set.copyOf(provider.supportedProductCategoryIds()),
                provider.serviceAreas() == null ? List.of() : provider.serviceAreas().stream()
                        .map(area -> new MatchingEngine.ServiceArea(
                                area.city(), area.state(), area.postalCode(), area.active())).toList(),
                provider.technicians() == null ? List.of() : provider.technicians().stream()
                        .map(technician -> new MatchingEngine.TechnicianSnapshot(
                                technician.technicianId(), technician.active(), technician.available(),
                                technician.skills() == null ? List.of() : technician.skills().stream()
                                        .map(skill -> new MatchingEngine.Skill(
                                                skill.name(),
                                                MatchingEngine.Expertise.valueOf(
                                                        skill.expertiseLevel().toUpperCase(java.util.Locale.ROOT)),
                                                skill.yearsExperience())).toList()))
                        .toList(),
                provider.feedback() == null || provider.feedback().averageRating() == null
                        || provider.feedback().reviewCount() == null
                        ? null : new MatchingEngine.Feedback(
                                provider.feedback().averageRating(), provider.feedback().reviewCount()));
    }
}
