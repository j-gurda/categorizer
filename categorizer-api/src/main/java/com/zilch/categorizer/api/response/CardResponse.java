package com.zilch.categorizer.api.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CardResponse(
        UUID id,
        UUID userId,
        // Last-4-digit masked form, e.g. "**** **** **** 1234". Full PAN is never returned.
        String cardNumberMasked,
        String status,
        BigDecimal balance,
        String currency,
        Instant createdAt
) {}
