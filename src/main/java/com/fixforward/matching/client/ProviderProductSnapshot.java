package com.fixforward.matching.client;

import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Product, model, brand and warranty data authorised for an eligible repair provider. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProviderProductSnapshot(
        UUID productId,
        String productName,
        String description,
        UUID categoryId,
        String categoryName,
        UUID modelId,
        String modelName,
        String modelNumber,
        String brandName,
        LocalDate warrantyStartDate,
        LocalDate warrantyEndDate,
        String warrantyProvider,
        String warrantyStatus) {
}
