package com.gurda.categorizer.service.categorization;

import static com.gurda.categorizer.domain.enums.Category.OTHER;
import static com.gurda.categorizer.service.categorization.CategorizationSource.AI;
import static com.gurda.categorizer.service.categorization.CategorizationSource.CACHE;
import static com.gurda.categorizer.service.categorization.CategorizationSource.FALLBACK;

import com.gurda.categorizer.domain.enums.Category;

/**
 * Outcome of merchant categorization — carries both the resolved
 * {@link Category} and the source that produced it.
 *
 * @param category resolved merchant category
 * @param source   where the category came from: {@code AI}, {@code CACHE}, or {@code FALLBACK}
 */
public record CategorizationResult(Category category, CategorizationSource source) {

    public static CategorizationResult fromAi(Category category) {
        return new CategorizationResult(category, AI);
    }

    public static CategorizationResult fromCache(Category category) {
        return new CategorizationResult(category, CACHE);
    }

    public static CategorizationResult fallback() {
        return new CategorizationResult(OTHER, FALLBACK);
    }
}
