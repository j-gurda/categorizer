package com.gurda.categorizer.service;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Request body for the OpenRouter / OpenAI-compatible chat completions endpoint.
 * Package-private — implementation detail of {@link CategorizationService}.
 */
record OpenRouterChatRequest(
        String model,
        List<Message> messages,
        @JsonProperty("max_tokens") int maxTokens,
        double temperature
) {
    record Message(String role, String content) {}
}
