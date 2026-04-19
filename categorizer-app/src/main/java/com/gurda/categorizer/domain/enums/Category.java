package com.gurda.categorizer.domain.enums;

/**
 * AI-resolved or cache-resolved merchant category.
 * Values must match the CHECK constraint in V3__transactions.sql.
 */
public enum Category {
    GROCERIES,
    DINING,
    TRANSPORT,
    ENTERTAINMENT,
    SHOPPING,
    HEALTH,
    TRAVEL,
    UTILITIES,
    OTHER
}
