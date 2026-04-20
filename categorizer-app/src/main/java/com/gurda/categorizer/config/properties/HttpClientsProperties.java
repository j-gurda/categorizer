package com.gurda.categorizer.config.properties;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.gurda.categorizer.config.HttpClientUseCase;

@ConfigurationProperties("app.http-clients")
public record HttpClientsProperties(Map<HttpClientUseCase, HttpUseCaseProperties> clients) {}
