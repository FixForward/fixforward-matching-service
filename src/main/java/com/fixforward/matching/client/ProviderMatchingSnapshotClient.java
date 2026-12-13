package com.fixforward.matching.client;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ProviderMatchingSnapshotClient {
    List<ProviderMatchingSnapshot> getCandidates(
            UUID productCategoryId, String city, String state, String postalCode,
            Instant requestedAppointmentStart, Instant requestedAppointmentEnd);
}
