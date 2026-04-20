package com.gurda.categorizer.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.openrouter")
public record OpenRouterProperties(String apiKey, String model, int maxTokens, double temperature) {}
