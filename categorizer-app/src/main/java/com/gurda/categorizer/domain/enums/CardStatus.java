package com.gurda.categorizer.domain.enums;

/**
 * Lifecycle state of a payment card.
 * Values must match the CHECK constraint in V2__cards.sql.
 */
public enum CardStatus {
    ACTIVE,
    BLOCKED
}
