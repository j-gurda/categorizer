package com.zilch.categorizer.api.response;

import java.math.BigDecimal;

public record CategoryBreakdown(
        String category,
        BigDecimal total,
        // Percentage of total spend in the requested period, rounded to 2 d.p.
        BigDecimal percentage
) {}
