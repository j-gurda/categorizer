package com.gurda.categorizer.config.properties;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.gurda.categorizer.config.RedisUseCase;

@ConfigurationProperties("app.redis")
public record RedisClientsProperties(Map<RedisUseCase, RedisUseCaseProperties> clients) {}
