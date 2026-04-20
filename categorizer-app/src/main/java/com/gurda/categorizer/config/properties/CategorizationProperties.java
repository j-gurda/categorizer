package com.gurda.categorizer.config.properties;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.categorization")
public record CategorizationProperties(Duration categoryCacheTtl) {}
