package com.gurda.categorizer.service;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.enums.CardStatus;

import static com.gurda.categorizer.api.error.ErrorCode.CARD_BLOCKED;
import static com.gurda.categorizer.api.error.ErrorCode.CARD_NOT_FOUND;
import static com.gurda.categorizer.api.error.ErrorCode.CONCURRENT_MODIFICATION;
import static com.gurda.categorizer.api.error.ErrorCode.CURRENCY_MISMATCH;
import static com.gurda.categorizer.api.error.ErrorCode.INSUFFICIENT_FUNDS;
import static com.gurda.categorizer.domain.enums.CardStatus.ACTIVE;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.repository.CardRepository;
import com.gurda.categorizer.domain.repository.TransactionRepository;
import com.gurda.categorizer.exception.CategorizerException;
import com.gurda.categorizer.exception.UserMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Phase 3 of the split-phase transaction flow — short write transaction.
 * <p>
 * Re-validates the card state inside the write transaction to guard against
 * changes that occurred between Phase 1 and Phase 3. Retries up to 3 times on
 * optimistic-lock conflicts caused by concurrent requests on the same card
 * (e.g. two simultaneous transactions racing on the {@code @Version} field).
 * After all retries are exhausted, {@link #recoverFromOptimisticLock} converts
 * the failure into a {@link ErrorCode#CONCURRENT_MODIFICATION} exception.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionPersister {

    private final CardRepository cardRepository;
    private final TransactionRepository transactionRepository;

    @Transactional
    @Retryable(
            retryFor  = ObjectOptimisticLockingFailureException.class,
            maxAttempts = 3,
            backoff   = @Backoff(delay = 50, multiplier = 2)
    )
    public Transaction persist(UUID cardId, String merchantName,
                               BigDecimal amount, String currency, Category category) {
        Card card = cardRepository.findById(cardId)
                .orElseThrow(() -> new CategorizerException(
                        CARD_NOT_FOUND,
                        "Card not found in Phase 3: " + cardId,
                        new UserMessage("Card not found.")
                ));

        revalidate(card, cardId, amount, currency);

        card.debit(amount);

        // Create as PENDING, complete within the same transaction.
        // A failure between save() and complete() rolls the whole TX back —
        // so PENDING is never committed as a permanent state in the happy path.
        Transaction transaction = new Transaction(card, merchantName, amount, currency, category);
        transactionRepository.save(transaction);
        transaction.complete();
        return transaction;
    }

    @Recover
    public Transaction recoverFromOptimisticLock(
            ObjectOptimisticLockingFailureException ex,
            UUID cardId, String merchantName,
            BigDecimal amount, String currency, Category category) {
        log.error("Phase 3 exhausted all retries for card={}: {}", cardId, ex.getMessage());
        throw new CategorizerException(
                CONCURRENT_MODIFICATION,
                "Optimistic lock conflict after retries for card: " + cardId,
                ex,
                new UserMessage("Could not complete the transaction due to concurrent activity. Please try again.")
        );
    }

    // ── Phase 3 guard — re-validates inside the write transaction ─────────────

    private void revalidate(Card card, UUID cardId, BigDecimal amount, String currency) {
        if (card.getStatus() != ACTIVE) {
            throw new CategorizerException(
                    CARD_BLOCKED,
                    "Card is blocked in Phase 3: " + cardId,
                    new UserMessage("Your card has been blocked and cannot process transactions.")
            );
        }
        if (!card.getCurrency().equals(currency)) {
            throw new CategorizerException(
                    CURRENCY_MISMATCH,
                    "Currency mismatch in Phase 3: card=" + card.getCurrency() + " tx=" + currency,
                    new UserMessage("Transaction currency does not match card currency.")
            );
        }
        if (card.getBalance().compareTo(amount) < 0) {
            throw new CategorizerException(
                    INSUFFICIENT_FUNDS,
                    "Insufficient funds in Phase 3: balance=" + card.getBalance() + " required=" + amount,
                    new UserMessage("Insufficient funds on your card.")
            );
        }
    }
}
