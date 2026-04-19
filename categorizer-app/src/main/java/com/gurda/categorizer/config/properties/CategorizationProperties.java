package com.gurda.categorizer.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("app.categorization")
public record CategorizationProperties(Duration categoryCacheTtl) {}
