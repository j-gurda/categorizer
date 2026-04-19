package com.gurda.categorizer.config.properties;

import com.gurda.categorizer.config.RedisUseCase;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties("app.redis")
public record RedisClientsProperties(Map<RedisUseCase, RedisUseCaseProperties> clients) {}
