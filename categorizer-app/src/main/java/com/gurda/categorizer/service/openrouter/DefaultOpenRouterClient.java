package com.gurda.categorizer.service.openrouter;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.config.properties.OpenRouterProperties;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.exception.CategorizerException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Thin wrapper around the OpenRouter Chat Completions API.
 * Single responsibility: make one HTTP call and map the response to an
 * {@link OpenRouterResponse} that includes token usage.
 * <p>
 * Callers should catch {@link CategorizerException} and {@link RuntimeException}
 * and apply their own fallback strategy — this class does not swallow errors.
 */
@Slf4j
@Component("defaultOpenRouterClient")
@RequiredArgsConstructor
class DefaultOpenRouterClient implements OpenRouterClient {

    private static final String SYSTEM_PROMPT =
            "You are a payment categorization engine. " +
            "Given a merchant name, respond with exactly one word from this list: " +
            "GROCERIES, DINING, TRANSPORT, ENTERTAINMENT, SHOPPING, HEALTH, TRAVEL, UTILITIES, OTHER. " +
            "No explanation, no punctuation — just the category word.";

    @Qualifier("openRouter")
    private final RestClient openRouterRestClient;

    private final OpenRouterProperties openRouterProperties;

    @Override
    public OpenRouterResponse categorize(String merchantName) {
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
                .uri(uriBuilder -> uriBuilder.path("/chat/completions").build())
                .body(request)
                .retrieve()
                .body(OpenRouterChatResponse.class);

        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new CategorizerException(
                    ErrorCode.AI_UNAVAILABLE, "Empty AI response for merchant: " + merchantName);
        }
        String content = response.choices().getFirst().message().content();
        if (content == null || content.isBlank()) {
            throw new CategorizerException(
                    ErrorCode.AI_UNAVAILABLE, "Blank AI content for merchant: " + merchantName);
        }

        Category category;
        try {
            category = Category.valueOf(content.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("AI returned unrecognised category '{}' for merchant '{}', using OTHER",
                    content.trim(), merchantName);
            category = Category.OTHER;
        }

        int promptTokens     = response.usage() != null ? response.usage().promptTokens()     : 0;
        int completionTokens = response.usage() != null ? response.usage().completionTokens() : 0;

        return new OpenRouterResponse(category, promptTokens, completionTokens);
    }
}
