package com.gurda.categorizer.service.openrouter;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
class OpenRouterClientObserver {

    void onUnrecognisedCategoryReturned(String merchantName, String rawContent) {
        log.warn("AI returned unrecognised category '{}' for merchant '{}', using OTHER", rawContent, merchantName);
    }
}
