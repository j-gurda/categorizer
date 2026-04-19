package com.gurda.categorizer.exception;

/**
 * Wrapper that marks a string as safe to expose to end users.
 * <p>
 * Using a distinct type rather than a plain {@code String} prevents developers
 * from accidentally passing a technical exception message where a user-facing
 * message is expected — the compiler rejects the mix-up.
 *
 * <pre>{@code
 * // compile error — String is not a UserMessage
 * throw new CategorizerException(CARD_NOT_FOUND, "db row missing", "Card not found");
 *
 * // correct
 * throw new CategorizerException(CARD_NOT_FOUND, "db row missing", new UserMessage("Card not found"));
 * }</pre>
 */
public record UserMessage(String value) {

    static final UserMessage UNKNOWN = new UserMessage("Unknown error occurred");
}
