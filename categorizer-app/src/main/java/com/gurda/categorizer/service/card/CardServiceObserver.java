package com.gurda.categorizer.service.card;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
class CardServiceObserver {

    void onCardCreated(UUID cardId, UUID userId, String maskedPan) {
        log.info("Card created: id={}, userId={}, maskedNumber={}", cardId, userId, maskedPan);
    }
}
