package com.gurda.categorizer.exception;

import com.gurda.categorizer.api.error.ErrorCode;

/**
 * Domain exception carrying an {@link ErrorCode} and a {@link UserMessage}.
 * <p>
 * The constructor message is the <em>technical</em> detail logged server-side and
 * placed in the RFC 7807 {@code detail} field. The {@link UserMessage} is the
 * <em>user-facing</em> text placed in the {@code userMessage} extension field —
 * it must be safe to display in a client UI.
 * <p>
 * Always throw a specific {@link ErrorCode}; reserve {@link ErrorCode#INTERNAL_ERROR}
 * for truly unexpected conditions.
 */
public class CategorizerException extends RuntimeException {

    private final ErrorCode  errorCode;
    private final UserMessage userMessage;

    // ── With explicit UserMessage ─────────────────────────────────────────────

    public CategorizerException(ErrorCode errorCode, String message, UserMessage userMessage) {
        super(message);
        this.errorCode   = errorCode;
        this.userMessage = userMessage;
    }

    public CategorizerException(ErrorCode errorCode, String message, Throwable cause, UserMessage userMessage) {
        super(message, cause);
        this.errorCode   = errorCode;
        this.userMessage = userMessage;
    }

    // ── Without UserMessage — defaults to "Unknown error occurred" ────────────

    public CategorizerException(ErrorCode errorCode, String message) {
        this(errorCode, message, UserMessage.UNKNOWN);
    }

    public CategorizerException(ErrorCode errorCode, String message, Throwable cause) {
        this(errorCode, message, cause, UserMessage.UNKNOWN);
    }

    // ── Accessors ─────────────────────────────────────────────────────────────

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public UserMessage getUserMessage() {
        return userMessage;
    }
}
