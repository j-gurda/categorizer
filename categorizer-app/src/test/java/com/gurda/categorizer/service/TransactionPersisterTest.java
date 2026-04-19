package com.gurda.categorizer.service;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.enums.TransactionStatus;

import static com.gurda.categorizer.api.error.ErrorCode.*;
import static com.gurda.categorizer.domain.enums.Category.*;
import static com.gurda.categorizer.domain.enums.TransactionStatus.COMPLETED;
import com.gurda.categorizer.domain.repository.CardRepository;
import com.gurda.categorizer.domain.repository.TransactionRepository;
import com.gurda.categorizer.exception.CategorizerException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionPersisterTest {

    @Mock CardRepository cardRepository;
    @Mock TransactionRepository transactionRepository;

    @InjectMocks TransactionPersister persister;

    // ── Happy path ────────────────────────────────────────────────────────────

    @Test
    void shouldDebitCardAndReturnCompletedTransaction_whenCardIsValid() {
        // given
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("1000.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        Transaction result = persister.persist(
                cardId, "Lidl", new BigDecimal("150.00"), "PLN", GROCERIES);

        // then
        assertThat(result.getStatus()).isEqualTo(COMPLETED);
        assertThat(result.getCategory()).isEqualTo(GROCERIES);
        assertThat(result.getMerchantName()).isEqualTo("Lidl");
        assertThat(card.getBalance()).isEqualByComparingTo(new BigDecimal("850.00"));
    }

    @Test
    void shouldSaveTransactionWithCorrectFields_whenCardIsValid() {
        // given
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("500.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
        when(transactionRepository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));

        // when
        persister.persist(cardId, "Biedronka", new BigDecimal("99.99"), "PLN", GROCERIES);

        // then
        Transaction saved = captor.getValue();
        assertThat(saved.getMerchantName()).isEqualTo("Biedronka");
        assertThat(saved.getAmount()).isEqualByComparingTo(new BigDecimal("99.99"));
        assertThat(saved.getCurrency()).isEqualTo("PLN");
        assertThat(saved.getCategory()).isEqualTo(GROCERIES);
    }

    // ── Guard failures ────────────────────────────────────────────────────────

    @Test
    void shouldThrowCardNotFound_whenCardDoesNotExist() {
        // given
        UUID cardId = UUID.randomUUID();
        when(cardRepository.findById(cardId)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() ->
                persister.persist(cardId, "Merchant", new BigDecimal("10.00"), "PLN", OTHER))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(CARD_NOT_FOUND));
    }

    @Test
    void shouldThrowCardBlocked_whenCardIsBlocked() {
        // given
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("1000.00"));
        card.block();
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        // when / then
        assertThatThrownBy(() ->
                persister.persist(cardId, "Merchant", new BigDecimal("10.00"), "PLN", OTHER))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(CARD_BLOCKED));
    }

    @Test
    void shouldThrowCurrencyMismatch_whenCurrencyDiffers() {
        // given
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("1000.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        // when / then
        assertThatThrownBy(() ->
                persister.persist(cardId, "Merchant", new BigDecimal("10.00"), "EUR", OTHER))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(CURRENCY_MISMATCH));
    }

    @Test
    void shouldThrowInsufficientFunds_whenBalanceTooLow() {
        // given
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("50.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        // when / then
        assertThatThrownBy(() ->
                persister.persist(cardId, "Merchant", new BigDecimal("100.00"), "PLN", OTHER))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(INSUFFICIENT_FUNDS));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Card activeCard(UUID cardId, String currency, BigDecimal balance) {
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 1234", currency, balance);
        org.springframework.test.util.ReflectionTestUtils.setField(card, "id", cardId);
        return card;
    }
}
