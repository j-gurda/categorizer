package com.gurda.categorizer.service;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.config.properties.OpenRouterProperties;
import com.gurda.categorizer.domain.enums.Category;

import static com.gurda.categorizer.api.error.ErrorCode.AI_UNAVAILABLE;
import static com.gurda.categorizer.domain.enums.Category.OTHER;
import com.gurda.categorizer.exception.CategorizerException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Thin wrapper around the OpenRouter Chat Completions API.
 * Single responsibility: make one HTTP call and map the response to a {@link Category}.
 * <p>
 * Callers should catch {@link CategorizerException} and {@link RuntimeException} and
 * apply their own fallback strategy — this class intentionally does not swallow errors.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OpenRouterClient {

    private static final String SYSTEM_PROMPT =
            "You are a payment categorization engine. " +
            "Given a merchant name, respond with exactly one word from this list: " +
            "GROCERIES, DINING, TRANSPORT, ENTERTAINMENT, SHOPPING, HEALTH, TRAVEL, UTILITIES, OTHER. " +
            "No explanation, no punctuation — just the category word.";

    @Qualifier("openRouter")
    private final RestClient openRouterRestClient;

    private final OpenRouterProperties openRouterProperties;

    /**
     * Calls the AI model and returns the resolved {@link Category}.
     * Returns {@link Category#OTHER} if the model responds with an unrecognised word.
     *
     * @throws CategorizerException with {@link ErrorCode#AI_UNAVAILABLE} on empty/null response
     * @throws RuntimeException     on HTTP / connection errors
     */
    public Category categorize(String merchantName) {
        var request = new OpenRouterChatRequest(
                openRouterProperties.model(),
                List.of(
                        new OpenRouterChatRequest.Message("system", SYSTEM_PROMPT),
                        new OpenRouterChatRequest.Message("user", "Merchant: " + merchantName)
                ),
                10,
                0.0
        );

        OpenRouterChatResponse response = openRouterRestClient.post()
                .uri(uriBuilder -> uriBuilder.path("/api/v1/chat/completions").build())
                .body(request)
                .retrieve()
                .body(OpenRouterChatResponse.class);

        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new CategorizerException(
                    AI_UNAVAILABLE, "Empty AI response for merchant: " + merchantName);
        }
        String content = response.choices().getFirst().message().content();
        if (content == null || content.isBlank()) {
            throw new CategorizerException(
                    AI_UNAVAILABLE, "Blank AI content for merchant: " + merchantName);
        }
        try {
            return Category.valueOf(content.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("AI returned unrecognised category '{}' for merchant '{}', using OTHER",
                    content.trim(), merchantName);
            return OTHER;
        }
    }
}
