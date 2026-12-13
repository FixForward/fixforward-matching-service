package com.fixforward.matching.client;

import java.util.UUID;

import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Calls the Repair Request Service's internal, authenticated matching snapshot API.
 * This client never derives matching facts from the readiness event.
 */
@Component
public class HttpRepairRequestMatchingSnapshotClient
        implements RepairRequestMatchingSnapshotClient {

    private static final String SNAPSHOT_PATH =
            "/internal/v1/repair-requests/{repairRequestId}/matching-snapshot";

    private final RestClient restClient;

    public HttpRepairRequestMatchingSnapshotClient(@Qualifier("repairRequestRestClient") RestClient repairRequestRestClient) {
        this.restClient = repairRequestRestClient;
    }

    @Override
    public RepairRequestMatchingSnapshot getSnapshot(UUID repairRequestId) {
        if (repairRequestId == null) {
            throw new IllegalArgumentException("repairRequestId must not be null");
        }

        try {
            RepairRequestMatchingSnapshot snapshot = restClient.get()
                    .uri(SNAPSHOT_PATH, repairRequestId)
                    .retrieve()
                    .body(RepairRequestMatchingSnapshot.class);

            if (snapshot == null) {
                throw new RepairRequestSnapshotException(
                        HttpStatusCode.valueOf(502),
                        "Repair Request Service returned an empty matching snapshot.");
            }

            validateSnapshot(repairRequestId, snapshot);
            return snapshot;

        } catch (RestClientResponseException exception) {
            throw new RepairRequestSnapshotException(
                    exception.getStatusCode(),
                    "Repair Request Service rejected the matching snapshot request (HTTP "
                            + exception.getStatusCode().value() + ").",
                    exception);
        } catch (RestClientException exception) {
            throw new RepairRequestSnapshotException(
                    HttpStatusCode.valueOf(503),
                    "Repair Request Service could not be reached or returned an unreadable response.",
                    exception);
        }
    }


    @Override
    public ProviderRepairRequestDetails getProviderDetails(UUID repairRequestId) {
        if (repairRequestId == null) {
            throw new IllegalArgumentException("repairRequestId must not be null");
        }
        try {
            ProviderRepairRequestDetails details = restClient.get()
                    .uri("/internal/v1/repair-requests/{repairRequestId}/provider-details", repairRequestId)
                    .retrieve()
                    .body(ProviderRepairRequestDetails.class);
            if (details == null || !repairRequestId.equals(details.repairRequestId())) {
                throw new RepairRequestSnapshotException(
                        HttpStatusCode.valueOf(502),
                        "Repair Request Service returned an empty or mismatched provider detail snapshot.");
            }
            return details;
        } catch (RestClientResponseException exception) {
            throw new RepairRequestSnapshotException(
                    exception.getStatusCode(),
                    "Repair Request Service rejected the provider detail request (HTTP "
                            + exception.getStatusCode().value() + ").",
                    exception);
        } catch (RestClientException exception) {
            throw new RepairRequestSnapshotException(
                    HttpStatusCode.valueOf(503),
                    "Repair Request Service could not be reached for provider details.",
                    exception);
        }
    }

    private void validateSnapshot(
            UUID requestedRepairRequestId,
            RepairRequestMatchingSnapshot snapshot) {

        if (!requestedRepairRequestId.equals(snapshot.repairRequestId())) {
            throw new RepairRequestSnapshotException(
                    HttpStatusCode.valueOf(502),
                    "Repair Request Service returned a snapshot for a different repair request.");
        }

        if (!"READY_FOR_MATCHING".equals(snapshot.status())) {
            throw new RepairRequestSnapshotException(
                    HttpStatusCode.valueOf(409),
                    "Repair request is not READY_FOR_MATCHING.");
        }

        if (snapshot.customerId() == null
                || snapshot.assessmentId() == null
                || snapshot.productId() == null
                || snapshot.productCategoryId() == null
                || snapshot.faultCategory() == null
                || snapshot.faultCategory().isBlank()
                || snapshot.requiredSkills() == null
                || snapshot.requiredSkills().isEmpty()
                || snapshot.serviceLocation() == null
                || blank(snapshot.serviceLocation().city())
                || blank(snapshot.serviceLocation().state())
                || blank(snapshot.serviceLocation().country())
                || snapshot.requestedAppointmentStart() == null
                || snapshot.requestedAppointmentEnd() == null
                || !snapshot.requestedAppointmentEnd().isAfter(snapshot.requestedAppointmentStart())
                || snapshot.snapshotVersion() != 2) {
            throw new RepairRequestSnapshotException(
                    HttpStatusCode.valueOf(409),
                    "Repair Request Service returned an incomplete or unsupported matching snapshot.");
        }

        if (snapshot.requiredSkills().stream().anyMatch(HttpRepairRequestMatchingSnapshotClient::blank)) {
            throw new RepairRequestSnapshotException(
                    HttpStatusCode.valueOf(409),
                    "Repair Request Service returned a blank required skill.");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
