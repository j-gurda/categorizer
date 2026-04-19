package com.gurda.categorizer.config;

import com.gurda.categorizer.config.properties.HttpUseCaseProperties;
import org.springframework.web.client.RestClient;

import java.util.Map;

public final class RestClientRegistry {

    public record Entry(RestClient client, HttpUseCaseProperties properties) {}

    private final Map<String, Entry> entries;

    public RestClientRegistry(Map<String, Entry> entries) {
        this.entries = entries;
    }

    public Entry getEntry(String useCaseName) {
        Entry entry = entries.get(useCaseName);
        if (entry == null) {
            throw new IllegalArgumentException("No REST client configured for use case: " + useCaseName);
        }
        return entry;
    }
}
