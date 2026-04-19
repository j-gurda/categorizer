package com.gurda.categorizer.service;

import static com.gurda.categorizer.api.error.ErrorCode.AI_UNAVAILABLE;
import static com.gurda.categorizer.domain.enums.Category.*;
import static com.gurda.categorizer.service.CategorizationSource.AI;
import static com.gurda.categorizer.service.CategorizationSource.CACHE;
import static com.gurda.categorizer.service.CategorizationSource.FALLBACK;
import com.gurda.categorizer.config.properties.CategorizationProperties;
import com.gurda.categorizer.exception.CategorizerException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategorizationServiceTest {

    @Mock JedisPool merchantCachePool;
    @Mock Jedis jedis;
    @Mock OpenRouterClient openRouterClient;

    CategorizationService service;

    @BeforeEach
    void setUp() {
        var categorizationProps = new CategorizationProperties(Duration.ofHours(24));
        service = new CategorizationService(merchantCachePool, openRouterClient, categorizationProps);
        when(merchantCachePool.getResource()).thenReturn(jedis);
    }

    // ── Cache hit ─────────────────────────────────────────────────────────────

    @Test
    void shouldReturnCachedCategory_whenCacheHit() {
        // given
        when(jedis.get("merchant:category:lidl")).thenReturn("GROCERIES");

        // when
        CategorizationResult result = service.categorize("Lidl");

        // then
        assertThat(result.category()).isEqualTo(GROCERIES);
        assertThat(result.source()).isEqualTo(CACHE);
        verify(openRouterClient, never()).categorize(any());
    }

    @Test
    void shouldEvictCorruptEntry_andFallThroughToAi_whenCachedValueIsInvalid() {
        // given
        when(jedis.get("merchant:category:lidl")).thenReturn("INVALID_CATEGORY");
        when(openRouterClient.categorize("Lidl")).thenReturn(GROCERIES);

        // when
        CategorizationResult result = service.categorize("Lidl");

        // then — corrupt entry evicted, AI consulted
        verify(jedis).del("merchant:category:lidl");
        assertThat(result.category()).isEqualTo(GROCERIES);
        assertThat(result.source()).isEqualTo(AI);
    }

    // ── AI path ───────────────────────────────────────────────────────────────

    @Test
    void shouldReturnAiCategory_whenCacheMiss() {
        // given
        when(jedis.get(anyString())).thenReturn(null);
        when(openRouterClient.categorize("Starbucks")).thenReturn(DINING);

        // when
        CategorizationResult result = service.categorize("Starbucks");

        // then
        assertThat(result.category()).isEqualTo(DINING);
        assertThat(result.source()).isEqualTo(AI);
    }

    @Test
    void shouldCacheAiResult_whenAiSucceeds() {
        // given
        when(jedis.get(anyString())).thenReturn(null);
        when(openRouterClient.categorize("Uber")).thenReturn(TRANSPORT);

        // when
        service.categorize("Uber");

        // then — category written to Redis with the configured TTL
        verify(jedis).setex(eq("merchant:category:uber"), anyLong(), eq("TRANSPORT"));
    }

    @Test
    void shouldReturnOther_whenAiReturnsOther() {
        // given — AI couldn't resolve a specific category (e.g. unrecognised merchant)
        when(jedis.get(anyString())).thenReturn(null);
        when(openRouterClient.categorize("SomeMerchant")).thenReturn(OTHER);

        // when
        CategorizationResult result = service.categorize("SomeMerchant");

        // then — source is AI (we still called the AI, it just said OTHER)
        assertThat(result.category()).isEqualTo(OTHER);
        assertThat(result.source()).isEqualTo(AI);
    }

    // ── Fallback paths ────────────────────────────────────────────────────────

    @Test
    void shouldReturnFallback_whenAiThrows() {
        // given
        when(jedis.get(anyString())).thenReturn(null);
        when(openRouterClient.categorize(anyString()))
                .thenThrow(new CategorizerException(AI_UNAVAILABLE, "down"));

        // when
        CategorizationResult result = service.categorize("SomeMerchant");

        // then
        assertThat(result.category()).isEqualTo(OTHER);
        assertThat(result.source()).isEqualTo(FALLBACK);
    }

    @Test
    void shouldFallThroughToAi_whenRedisLookupThrows() {
        // given — Redis pool throws on both tryCache and writeCache
        when(merchantCachePool.getResource())
                .thenThrow(new RuntimeException("Redis unavailable"));
        when(openRouterClient.categorize(anyString())).thenReturn(DINING);

        // when
        CategorizationResult result = service.categorize("AnyMerchant");

        // then — Redis failed but AI succeeded; writeCache failure is swallowed
        assertThat(result.category()).isEqualTo(DINING);
        assertThat(result.source()).isEqualTo(AI);
    }

    @Test
    void shouldReturnFallback_whenBothRedisAndAiFail() {
        // given
        when(merchantCachePool.getResource())
                .thenThrow(new RuntimeException("Redis unavailable"));
        when(openRouterClient.categorize(anyString()))
                .thenThrow(new RuntimeException("AI unavailable"));

        // when
        CategorizationResult result = service.categorize("AnyMerchant");

        // then
        assertThat(result.source()).isEqualTo(FALLBACK);
    }
}
