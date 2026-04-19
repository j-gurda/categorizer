package com.gurda.categorizer.config.properties;

import com.gurda.categorizer.config.HttpClientUseCase;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties("app.http-clients")
public record HttpClientsProperties(Map<HttpClientUseCase, HttpUseCaseProperties> clients) {}
