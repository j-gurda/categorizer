package com.gurda.categorizer.service.user;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
class UserServiceObserver {

    void onUserCreated(UUID userId, String email) {
        log.info("User created: id={}, email={}", userId, email);
    }

    void onSpendingSummaryGenerated(UUID userId, String currency, BigDecimal total, int categoryCount) {
        log.info(
                "Spending summary generated: userId={}, currency={}, total={}, categories={}",
                userId,
                currency,
                total,
                categoryCount);
    }
}
