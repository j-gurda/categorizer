package com.gurda.categorizer.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties("app.redis")
public record RedisClientsProperties(Map<String, RedisUseCaseProperties> clients) {}
