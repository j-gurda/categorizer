package com.gurda.categorizer.service.openrouter;

public interface OpenRouterClient {
    /**
     * Calls the AI model for the given merchant name and returns the resolved category
     * together with token usage reported by the API.
     *
     * @throws com.gurda.categorizer.exception.CategorizerException on empty/null response
     * @throws RuntimeException on HTTP or connection errors
     */
    OpenRouterResponse categorize(String merchantName);
}
