package com.gurda.categorizer.domain.enums;

/**
 * Lifecycle state of a transaction in the split-phase flow.
 * PENDING is transient — a transaction moves to COMPLETED or FAILED
 * by the end of Phase 3.  Values must match the CHECK constraint in V3__transactions.sql.
 */
public enum TransactionStatus {
    PENDING,
    COMPLETED,
    FAILED
}
