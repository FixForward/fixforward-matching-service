package com.fixforward.matching.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import com.fixforward.matching.client.ProviderMatchingSnapshot;
import com.fixforward.matching.client.ProviderMatchingSnapshotClient;
import com.fixforward.matching.client.RepairRequestMatchingSnapshot;
import com.fixforward.matching.domain.MatchingEngine;
import com.fixforward.matching.entity.MatchingResultEntity;
import com.fixforward.matching.repository.MatchingResultRepository;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates provider discovery, deterministic evaluation and result persistence. */
@Service
public class MatchingOrchestrationService {
    private final ProviderMatchingSnapshotClient providerClient;
    private final MatchingEngine matchingEngine;
    private final MatchingResultRepository resultRepository;
    private final MessageConverter messageConverter;

    public MatchingOrchestrationService(
            ProviderMatchingSnapshotClient providerClient,
            MatchingEngine matchingEngine,
            MatchingResultRepository resultRepository,
            MessageConverter matchingRabbitMessageConverter) {
        this.providerClient = providerClient;
        this.matchingEngine = matchingEngine;
        this.resultRepository = resultRepository;
        this.messageConverter = matchingRabbitMessageConverter;
    }

    @Transactional
    public MatchingEngine.Evaluation evaluateAndPersist(RepairRequestMatchingSnapshot request) {
        Instant availableAt = Instant.now();
        List<ProviderMatchingSnapshot> providerSnapshots = providerClient.getCandidates(
                request.productCategoryId(), request.serviceLocation().city(),
                request.serviceLocation().state(), request.serviceLocation().postalCode(), availableAt);
        List<MatchingEngine.ProviderSnapshot> providers = providerSnapshots == null
                ? List.of() : providerSnapshots.stream().map(this::toDomain).toList();

        MatchingEngine.RequestSnapshot requestSnapshot = new MatchingEngine.RequestSnapshot(
                request.repairRequestId(), request.assessmentId(), request.productCategoryId(),
                request.requiredSkills(), new MatchingEngine.ServiceLocation(
                        request.serviceLocation().city(), request.serviceLocation().state(),
                        request.serviceLocation().postalCode()));

        MatchingEngine.Evaluation evaluation = matchingEngine.evaluate(requestSnapshot, providers);
        Message serializedEvaluation = messageConverter.toMessage(evaluation, new MessageProperties());
        String resultJson = new String(serializedEvaluation.getBody(), StandardCharsets.UTF_8);

        MatchingResultEntity result = resultRepository.findByRepairRequestId(request.repairRequestId())
                .orElseGet(() -> new MatchingResultEntity(request.repairRequestId(),
                        request.assessmentId(), evaluation.outcome(),
                        evaluation.rankingVersion(), resultJson));
        result.replaceEvaluation(request.assessmentId(), evaluation.outcome(),
                evaluation.rankingVersion(), resultJson);
        resultRepository.save(result);
        return evaluation;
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
