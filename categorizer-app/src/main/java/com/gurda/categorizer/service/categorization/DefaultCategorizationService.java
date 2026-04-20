package com.gurda.categorizer.service.categorization;

import com.gurda.categorizer.config.properties.CategorizationProperties;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.service.openrouter.OpenRouterClient;
import com.gurda.categorizer.service.openrouter.OpenRouterResponse;

import static com.gurda.categorizer.service.categorization.CategorizationResult.fallback;
import static com.gurda.categorizer.service.categorization.CategorizationResult.fromAi;
import static com.gurda.categorizer.service.categorization.CategorizationResult.fromCache;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

/**
 * Resolves a merchant category using a cache-aside strategy:
 * <ol>
 *   <li>Redis lookup — returns immediately on hit.</li>
 *   <li>AI call ({@link OpenRouterClient}) — caches the result on success.</li>
 *   <li>Fallback — returns {@link Category#OTHER} when both Redis and AI fail.</li>
 * </ol>
 * <p>
 * Never propagates infrastructure exceptions — all degraded paths are handled
 * internally so the calling transaction flow is never interrupted by a cache or
 * AI outage.
 */
@Slf4j
@Service("defaultCategorizationService")
@RequiredArgsConstructor
class DefaultCategorizationService implements CategorizationService {

    private static final String KEY_PREFIX = "merchant:category:";

    @Qualifier("merchantCache")
    private final JedisPool merchantCachePool;

    @Qualifier("defaultOpenRouterClient")
    private final OpenRouterClient openRouterClient;

    private final CategorizationProperties categorizationProperties;

    @Override
    public CategorizationResult categorize(String merchantName) {
        String key = KEY_PREFIX + merchantName.toLowerCase();

        CategorizationResult cached = tryCache(key);
        if (cached != null) {
            return cached;
        }
        return tryAi(merchantName, key);
    }

    // ── Cache phase ───────────────────────────────────────────────────────────

    private CategorizationResult tryCache(String key) {
        try (Jedis jedis = merchantCachePool.getResource()) {
            String value = jedis.get(key);
            if (value == null) {
                return null;
            }
            try {
                return fromCache(Category.valueOf(value));
            } catch (IllegalArgumentException e) {
                log.warn("Evicting corrupt cache entry key='{}' value='{}'", key, value);
                jedis.del(key);
                return null;
            }
        } catch (Exception e) {
            log.warn("Redis lookup failed for key='{}': {}", key, e.getMessage());
            return null;
        }
    }

    // ── AI phase ──────────────────────────────────────────────────────────────

    private CategorizationResult tryAi(String merchantName, String cacheKey) {
        try {
            OpenRouterResponse response = openRouterClient.categorize(merchantName);
            writeCache(cacheKey, response.category());
            return fromAi(response.category());
        } catch (Exception e) {
            log.warn("AI categorization failed for merchant='{}', falling back to OTHER: {}",
                    merchantName, e.getMessage());
            return fallback();
        }
    }

    // ── Cache write ───────────────────────────────────────────────────────────

    private void writeCache(String key, Category category) {
        long ttlSeconds = categorizationProperties.categoryCacheTtl().getSeconds();
        try (Jedis jedis = merchantCachePool.getResource()) {
            jedis.setex(key, ttlSeconds, category.name());
        } catch (Exception e) {
            log.warn("Failed to write category to cache key='{}': {}", key, e.getMessage());
        }
    }
}
