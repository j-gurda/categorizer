package com.gurda.categorizer.service.openrouter;

import com.gurda.categorizer.domain.enums.Category;

/**
 * Result of a single OpenRouter categorization call.
 * Carries the resolved {@link Category} plus the token counts reported by the API,
 * so the instrumentation layer can record usage metrics without coupling to the
 * HTTP response structure.
 *
 * @param category       resolved merchant category
 * @param promptTokens   number of input (prompt) tokens consumed
 * @param completionTokens number of output (completion) tokens consumed
 */
public record OpenRouterResponse(Category category, int promptTokens, int completionTokens) {}
