package com.gurda.categorizer.service.openrouter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
class OpenRouterClientObserver {

    void onUnrecognisedCategoryReturned(String merchantName, String rawContent) {
        log.warn("AI returned unrecognised category '{}' for merchant '{}', using OTHER",
                rawContent, merchantName);
    }
}
