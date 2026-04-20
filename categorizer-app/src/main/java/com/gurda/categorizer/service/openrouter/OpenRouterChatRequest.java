package com.gurda.categorizer.service.openrouter;

import java.util.List;

/**
 * Request body for the OpenRouter / OpenAI-compatible chat completions endpoint.
 * Package-private — implementation detail of {@link DefaultOpenRouterClient}.
 */
record OpenRouterChatRequest(String model, List<Message> messages, int maxTokens, double temperature) {
    record Message(String role, String content) {}
}
