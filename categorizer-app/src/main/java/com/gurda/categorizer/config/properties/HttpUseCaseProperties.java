package com.gurda.categorizer.config.properties;

import java.time.Duration;

public record HttpUseCaseProperties(
        String baseUrl,
        String apiKey,
        String model,
        int maxTotal,
        int maxPerRoute,
        Duration connectTimeout,
        Duration responseTimeout,
        Duration connectionRequestTimeout
) {}
