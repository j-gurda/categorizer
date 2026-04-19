package com.gurda.categorizer.config;

import redis.clients.jedis.JedisPool;

import java.util.Map;

public final class RedisClientRegistry {

    private final Map<String, JedisPool> pools;

    public RedisClientRegistry(Map<String, JedisPool> pools) {
        this.pools = pools;
    }

    public JedisPool getPool(String useCaseName) {
        JedisPool pool = pools.get(useCaseName);
        if (pool == null) {
            throw new IllegalArgumentException("No Redis pool configured for use case: " + useCaseName);
        }
        return pool;
    }

    public Map<String, JedisPool> all() {
        return pools;
    }
}
