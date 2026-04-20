package com.gurda.categorizer.service.transaction;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.service.categorization.CategorizationSource;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
class TransactionServiceObserver {

    void onTransactionCreated(
            UUID txId,
            UUID cardId,
            String merchantName,
            BigDecimal amount,
            Category category,
            CategorizationSource source) {
        log.info(
                "Transaction created: id={}, cardId={}, merchant={}, amount={}, category={}, source={}",
                txId,
                cardId,
                merchantName,
                amount,
                category,
                source);
    }

    void onPersistRetryExhausted(UUID cardId, String reason) {
        log.error("Phase 3 exhausted all retries for card={}: {}", cardId, reason);
    }
}
