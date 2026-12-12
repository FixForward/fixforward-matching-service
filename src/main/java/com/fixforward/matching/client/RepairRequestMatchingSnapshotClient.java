package com.fixforward.matching.client;

import java.util.UUID;

public interface RepairRequestMatchingSnapshotClient {
    RepairRequestMatchingSnapshot getSnapshot(UUID repairRequestId);

    ProviderRepairRequestDetails getProviderDetails(UUID repairRequestId);
}
