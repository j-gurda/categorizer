package com.gurda.categorizer.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties("app.http-clients")
public record HttpClientsProperties(Map<String, HttpUseCaseProperties> clients) {}
