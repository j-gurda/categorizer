package com.gurda.categorizer.api.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        UUID cardId,
        String merchantName,
        BigDecimal amount,
        String currency,
        String category,
        String status,
        Instant createdAt,
        Metadata metadata
) {
    /**
     * Enrichment added on the way out to record how the category was resolved.
     *
     * @param categorySource {@code AI}, {@code CACHE}, or {@code FALLBACK}
     */
    public record Metadata(String categorySource) {}
}
