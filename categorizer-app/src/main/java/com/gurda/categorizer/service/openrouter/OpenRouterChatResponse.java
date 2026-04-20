package com.gurda.categorizer.service.openrouter;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Minimal response body for the OpenRouter / OpenAI-compatible chat completions endpoint.
 * Only fields we actually consume are mapped; extra JSON fields are ignored by Jackson.
 * Package-private — implementation detail of {@link DefaultOpenRouterClient}.
 */
record OpenRouterChatResponse(List<Choice> choices, Usage usage) {
    record Choice(Message message) {}
    record Message(String content) {}
    record Usage(
            @JsonProperty("prompt_tokens")     int promptTokens,
            @JsonProperty("completion_tokens") int completionTokens
    ) {}
}
