package com.gurda.categorizer.config;

import com.gurda.categorizer.config.properties.RedisClientsProperties;
import com.gurda.categorizer.config.properties.RedisUseCaseProperties;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import java.util.LinkedHashMap;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
class RedisClientConfiguration {

    @Bean
    RedisClientRegistry redisClientRegistry(RedisClientsProperties properties) {
        Map<String, JedisPool> pools = new LinkedHashMap<>();

        properties.clients().forEach((useCaseName, props) -> {
            JedisPool pool = buildPool(props);
            pools.put(useCaseName, pool);
        });

        return new RedisClientRegistry(Map.copyOf(pools));
    }

    private JedisPool buildPool(RedisUseCaseProperties props) {
        JedisPoolConfig config = new JedisPoolConfig();
        config.setMaxTotal(props.maxTotal());
        config.setMaxIdle(props.maxIdle());
        config.setMinIdle(props.minIdle());
        config.setBlockWhenExhausted(true);
        config.setMaxWait(props.maxWait());
        // Validate connections on borrow to avoid serving stale connections
        config.setTestOnBorrow(true);
        return new JedisPool(config, props.host(), props.port());
    }
}
