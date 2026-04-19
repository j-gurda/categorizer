package com.gurda.categorizer.api.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SpendingSummaryResponse(
        UUID userId,
        String currency,
        BigDecimal totalSpent,
        List<CategoryBreakdown> breakdown,
        // Inclusive lower bound of the queried period, null if unbounded.
        Instant from,
        // Inclusive upper bound of the queried period, null if unbounded.
        Instant to
) {}
