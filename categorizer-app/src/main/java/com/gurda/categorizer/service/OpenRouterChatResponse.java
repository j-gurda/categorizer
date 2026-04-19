package com.gurda.categorizer.service;

import java.util.List;

/**
 * Minimal response body for the OpenRouter / OpenAI-compatible chat completions endpoint.
 * Only fields we actually consume are mapped; extra JSON fields are ignored by Jackson.
 * Package-private — implementation detail of {@link CategorizationService}.
 */
record OpenRouterChatResponse(List<Choice> choices) {
    record Choice(Message message) {}
    record Message(String content) {}
}
