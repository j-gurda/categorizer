package com.gurda.categorizer.config.properties;

import java.time.Duration;

public record RedisUseCaseProperties(
        String host,
        int port,
        int maxTotal,
        int maxIdle,
        int minIdle,
        Duration maxWait,
        Duration categoryTtl
) {}
