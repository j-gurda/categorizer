package com.gurda.categorizer.service.card;

import java.util.UUID;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
class CardServiceObserver {

    void onCardCreated(UUID cardId, UUID userId, String maskedPan) {
        log.info("Card created: id={}, userId={}, maskedNumber={}", cardId, userId, maskedPan);
    }
}
