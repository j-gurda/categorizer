package com.gurda.categorizer.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class MetricsConfiguration {

    /**
     * Binds per-use-case Jedis pool gauges to Micrometer.
     * <p>
     * JVM memory/GC/thread metrics and HikariCP pool metrics are registered
     * automatically by Spring Boot's actuator auto-configuration — no explicit
     * beans needed here for those.
     */
    @Bean
    MeterBinder jedisPoolMetrics(RedisClientRegistry registry) {
        return meterRegistry -> registry.all().forEach((useCaseName, pool) ->  {
            Gauge.builder("jedis.pool.active", pool, p -> (double) p.getNumActive())
                    .tag("use_case", useCaseName)
                    .description("Active (borrowed) Jedis connections")
                    .register(meterRegistry);

            Gauge.builder("jedis.pool.idle", pool, p -> (double) p.getNumIdle())
                    .tag("use_case", useCaseName)
                    .description("Idle Jedis connections")
                    .register(meterRegistry);

            Gauge.builder("jedis.pool.waiters", pool, p -> (double) p.getNumWaiters())
                    .tag("use_case", useCaseName)
                    .description("Threads waiting for a Jedis connection")
                    .register(meterRegistry);
        });
    }
}
