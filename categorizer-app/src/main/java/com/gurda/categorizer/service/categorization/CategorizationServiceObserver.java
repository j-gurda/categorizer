package com.gurda.categorizer.service.categorization;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
class CategorizationServiceObserver {

    void onCacheEntryEvicted(String key, String corruptValue) {
        log.warn("Evicting corrupt cache entry key='{}' value='{}'", key, corruptValue);
    }

    void onCacheLookupFailed(String key, String reason) {
        log.warn("Redis lookup failed for key='{}': {}", key, reason);
    }

    void onAiCategorizationFailed(String merchantName, String reason) {
        log.warn("AI categorization failed for merchant='{}', falling back to OTHER: {}", merchantName, reason);
    }

    void onCacheWriteFailed(String key, String reason) {
        log.warn("Failed to write category to cache key='{}': {}", key, reason);
    }
}
