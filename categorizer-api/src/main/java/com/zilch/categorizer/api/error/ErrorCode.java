package com.zilch.categorizer.api.error;

/**
 * Exhaustive list of application-level error codes.
 * <p>
 * Placed in the API module so that consumers can handle errors programmatically
 * without depending on the application module. The HTTP status mapping lives in
 * the application module's {@code GlobalExceptionHandler}.
 */
public enum ErrorCode {

    // ── 400 Bad Request ──────────────────────────────────────────────────────
    INVALID_INPUT,
    CURRENCY_MISMATCH,

    // ── 402 Payment Required ─────────────────────────────────────────────────
    INSUFFICIENT_FUNDS,

    // ── 404 Not Found ────────────────────────────────────────────────────────
    USER_NOT_FOUND,
    CARD_NOT_FOUND,
    TRANSACTION_NOT_FOUND,

    // ── 409 Conflict ─────────────────────────────────────────────────────────
    USER_ALREADY_EXISTS,
    CARD_BLOCKED,
    CONCURRENT_MODIFICATION,

    // ── 500 Internal Server Error ─────────────────────────────────────────────
    INTERNAL_ERROR,

    // ── 503 Service Unavailable ───────────────────────────────────────────────
    AI_UNAVAILABLE,
    CACHE_UNAVAILABLE,
    DB_UNAVAILABLE,
}
