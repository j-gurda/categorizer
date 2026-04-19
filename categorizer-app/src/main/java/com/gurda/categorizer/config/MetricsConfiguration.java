package com.gurda.categorizer.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.binder.httpcomponents.hc5.PoolingHttpClientConnectionManagerMetricsBinder;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import redis.clients.jedis.JedisPool;

@Configuration(proxyBeanMethods = false)
class MetricsConfiguration {

    @Bean
    MeterBinder merchantCachePoolMetrics(@Qualifier("merchantCache") JedisPool pool) {
        return registry -> {
            Gauge.builder("jedis.pool.active",  pool, p -> (double) p.getNumActive())
                    .tag("use_case", RedisUseCase.MERCHANT_CACHE.name())
                    .description("Active (borrowed) Jedis connections")
                    .register(registry);
            Gauge.builder("jedis.pool.idle",    pool, p -> (double) p.getNumIdle())
                    .tag("use_case", RedisUseCase.MERCHANT_CACHE.name())
                    .description("Idle Jedis connections")
                    .register(registry);
            Gauge.builder("jedis.pool.waiters", pool, p -> (double) p.getNumWaiters())
                    .tag("use_case", RedisUseCase.MERCHANT_CACHE.name())
                    .description("Threads waiting for a Jedis connection")
                    .register(registry);
        };
    }

    @Bean
    MeterBinder openRouterConnectionPoolMetrics(
            @Qualifier("openRouter") PoolingHttpClientConnectionManager connectionManager) {
        return new PoolingHttpClientConnectionManagerMetricsBinder(
                connectionManager, HttpClientUseCase.OPEN_ROUTER.name());
    }
}
