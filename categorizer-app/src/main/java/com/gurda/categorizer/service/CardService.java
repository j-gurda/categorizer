package com.gurda.categorizer.service;

import com.gurda.categorizer.api.request.CreateCardRequest;
import com.gurda.categorizer.api.response.CardResponse;
import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.enums.CardStatus;

import static com.gurda.categorizer.api.error.ErrorCode.CARD_BLOCKED;
import static com.gurda.categorizer.api.error.ErrorCode.CARD_NOT_FOUND;
import static com.gurda.categorizer.api.error.ErrorCode.CURRENCY_MISMATCH;
import static com.gurda.categorizer.api.error.ErrorCode.INSUFFICIENT_FUNDS;
import static com.gurda.categorizer.api.error.ErrorCode.USER_NOT_FOUND;
import static com.gurda.categorizer.domain.enums.CardStatus.ACTIVE;
import com.gurda.categorizer.domain.repository.CardRepository;
import com.gurda.categorizer.domain.repository.UserRepository;
import com.gurda.categorizer.exception.CategorizerException;
import com.gurda.categorizer.exception.UserMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CardService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final CardRepository cardRepository;
    private final UserRepository userRepository;

    @Transactional
    public CardResponse createCard(CreateCardRequest request) {
        User user = userRepository.findById(request.userId())
                .orElseThrow(() -> new CategorizerException(
                        USER_NOT_FOUND,
                        "User not found for card creation: " + request.userId(),
                        new UserMessage("User not found.")
                ));
        Card card = cardRepository.save(
                new Card(user, generateMaskedPan(), request.currency(), request.initialBalance()));
        log.info("Card created: id={}, userId={}, maskedNumber={}", card.getId(), user.getId(), card.getCardNumberMasked());
        return toResponse(card);
    }

    @Transactional(readOnly = true)
    public CardResponse getCard(UUID cardId) {
        return cardRepository.findById(cardId)
                .map(this::toResponse)
                .orElseThrow(() -> new CategorizerException(
                        CARD_NOT_FOUND,
                        "Card not found: " + cardId,
                        new UserMessage("Card not found.")
                ));
    }

    /**
     * Phase 1 of the split-phase transaction flow — runs in a read-only transaction.
     * <p>
     * Validates that the card exists, is {@code ACTIVE}, has a matching currency,
     * and holds sufficient balance. Throws {@link CategorizerException} on any violation
     * so the caller can reject the transaction before any write occurs.
     */
    @Transactional(readOnly = true)
    public void validateForTransaction(UUID cardId, BigDecimal amount, String currency) {
        Card card = cardRepository.findById(cardId)
                .orElseThrow(() -> new CategorizerException(
                        CARD_NOT_FOUND,
                        "Card not found in Phase 1: " + cardId,
                        new UserMessage("Card not found.")
                ));

        if (card.getStatus() != ACTIVE) {
            throw new CategorizerException(
                    CARD_BLOCKED,
                    "Card is blocked in Phase 1: " + cardId,
                    new UserMessage("Your card has been blocked and cannot process transactions.")
            );
        }
        if (!card.getCurrency().equals(currency)) {
            throw new CategorizerException(
                    CURRENCY_MISMATCH,
                    "Currency mismatch in Phase 1: card=" + card.getCurrency() + " tx=" + currency,
                    new UserMessage("Transaction currency does not match card currency.")
            );
        }
        if (card.getBalance().compareTo(amount) < 0) {
            throw new CategorizerException(
                    INSUFFICIENT_FUNDS,
                    "Insufficient funds in Phase 1: balance=" + card.getBalance() + " required=" + amount,
                    new UserMessage("Insufficient funds on your card.")
            );
        }
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    CardResponse toResponse(Card card) {
        return new CardResponse(
                card.getId(),
                card.getUser().getId(),
                card.getCardNumberMasked(),
                card.getStatus().name(),
                card.getBalance(),
                card.getCurrency(),
                card.getCreatedAt()
        );
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static String generateMaskedPan() {
        // Only the last 4 digits are stored; the full PAN is never persisted.
        int last4 = SECURE_RANDOM.nextInt(10_000);
        return String.format("**** **** **** %04d", last4);
    }
}
