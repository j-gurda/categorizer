package com.gurda.categorizer.service.categorization;

import static com.gurda.categorizer.api.error.ErrorCode.AI_UNAVAILABLE;
import static com.gurda.categorizer.domain.enums.Category.*;
import static com.gurda.categorizer.service.categorization.CategorizationSource.AI;
import static com.gurda.categorizer.service.categorization.CategorizationSource.CACHE;
import static com.gurda.categorizer.service.categorization.CategorizationSource.FALLBACK;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gurda.categorizer.config.properties.CategorizationProperties;
import com.gurda.categorizer.exception.CategorizerException;
import com.gurda.categorizer.service.openrouter.OpenRouterClient;
import com.gurda.categorizer.service.openrouter.OpenRouterResponse;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

@ExtendWith(MockitoExtension.class)
class CategorizationServiceTest {

    @Mock
    JedisPool merchantCachePool;

    @Mock
    Jedis jedis;

    @Mock
    OpenRouterClient openRouterClient;

    @Mock
    CategorizationServiceObserver observer;

    DefaultCategorizationService service;

    @BeforeEach
    void setUp() {
        var categorizationProps = new CategorizationProperties(Duration.ofHours(24));
        service = new DefaultCategorizationService(merchantCachePool, openRouterClient, categorizationProps, observer);
        when(merchantCachePool.getResource()).thenReturn(jedis);
    }

    @Test
    void shouldReturnCachedCategorywhenCacheHit() {
        when(jedis.get("merchant:category:lidl")).thenReturn("GROCERIES");

        CategorizationResult result = service.categorize("Lidl");

        assertThat(result.category()).isEqualTo(GROCERIES);
        assertThat(result.source()).isEqualTo(CACHE);
        verify(openRouterClient, never()).categorize(any());
        verifyNoInteractions(observer);
    }

    @Test
    void shouldEvictCorruptEntryandFallThroughToAi_whenCachedValueIsInvalid() {
        when(jedis.get("merchant:category:lidl")).thenReturn("INVALID_CATEGORY");
        when(openRouterClient.categorize("Lidl")).thenReturn(new OpenRouterResponse(GROCERIES, 10, 3));

        CategorizationResult result = service.categorize("Lidl");

        verify(jedis).del("merchant:category:lidl");
        assertThat(result.category()).isEqualTo(GROCERIES);
        assertThat(result.source()).isEqualTo(AI);
        verify(observer).onCacheEntryEvicted("merchant:category:lidl", "INVALID_CATEGORY");
    }

    @Test
    void shouldReturnAiCategorywhenCacheMiss() {
        when(jedis.get(anyString())).thenReturn(null);
        when(openRouterClient.categorize("Starbucks")).thenReturn(new OpenRouterResponse(DINING, 12, 2));

        CategorizationResult result = service.categorize("Starbucks");

        assertThat(result.category()).isEqualTo(DINING);
        assertThat(result.source()).isEqualTo(AI);
    }

    @Test
    void shouldCacheAiResultwhenAiSucceeds() {
        when(jedis.get(anyString())).thenReturn(null);
        when(openRouterClient.categorize("Uber")).thenReturn(new OpenRouterResponse(TRANSPORT, 11, 2));

        service.categorize("Uber");

        verify(jedis).setex(eq("merchant:category:uber"), anyLong(), eq("TRANSPORT"));
    }

    @Test
    void shouldReturnOtherwhenAiReturnsOther() {
        when(jedis.get(anyString())).thenReturn(null);
        when(openRouterClient.categorize("SomeMerchant")).thenReturn(new OpenRouterResponse(OTHER, 10, 2));

        CategorizationResult result = service.categorize("SomeMerchant");

        assertThat(result.category()).isEqualTo(OTHER);
        assertThat(result.source()).isEqualTo(AI);
    }

    @Test
    void shouldReturnFallbackwhenAiThrows() {
        when(jedis.get(anyString())).thenReturn(null);
        when(openRouterClient.categorize(anyString())).thenThrow(new CategorizerException(AI_UNAVAILABLE, "down"));

        CategorizationResult result = service.categorize("SomeMerchant");

        assertThat(result.category()).isEqualTo(OTHER);
        assertThat(result.source()).isEqualTo(FALLBACK);
        verify(observer).onAiCategorizationFailed(eq("SomeMerchant"), anyString());
    }

    @Test
    void shouldFallThroughToAiwhenRedisLookupThrows() {
        when(merchantCachePool.getResource()).thenThrow(new RuntimeException("Redis unavailable"));
        when(openRouterClient.categorize(anyString())).thenReturn(new OpenRouterResponse(DINING, 12, 2));

        CategorizationResult result = service.categorize("AnyMerchant");

        assertThat(result.category()).isEqualTo(DINING);
        assertThat(result.source()).isEqualTo(AI);
        verify(observer).onCacheLookupFailed(eq("merchant:category:anymerchant"), anyString());
    }

    @Test
    void shouldReturnFallbackwhenBothRedisAndAiFail() {
        when(merchantCachePool.getResource()).thenThrow(new RuntimeException("Redis unavailable"));
        when(openRouterClient.categorize(anyString())).thenThrow(new RuntimeException("AI unavailable"));

        CategorizationResult result = service.categorize("AnyMerchant");

        assertThat(result.source()).isEqualTo(FALLBACK);
        verify(observer).onCacheLookupFailed(eq("merchant:category:anymerchant"), anyString());
        verify(observer).onAiCategorizationFailed(eq("AnyMerchant"), anyString());
    }
}
