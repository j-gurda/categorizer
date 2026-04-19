package com.gurda.categorizer.config;

import com.gurda.categorizer.config.properties.RedisClientsProperties;
import com.gurda.categorizer.config.properties.RedisUseCaseProperties;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

@Configuration(proxyBeanMethods = false)
class RedisClientConfiguration {

    @Bean
    @Qualifier("merchantCache")
    JedisPool merchantCachePool(RedisClientsProperties redisClientsProperties) {
        RedisUseCaseProperties props = redisClientsProperties.clients().get(RedisUseCase.MERCHANT_CACHE);
        JedisPoolConfig config = new JedisPoolConfig();
        config.setMaxTotal(props.maxTotal());
        config.setMaxIdle(props.maxIdle());
        config.setMinIdle(props.minIdle());
        config.setBlockWhenExhausted(true);
        config.setMaxWait(props.maxWait());
        config.setTestOnBorrow(true);
        return new JedisPool(config, props.host(), props.port());
    }
}
