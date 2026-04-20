package com.gurda.categorizer.service.transaction;

import static com.gurda.categorizer.api.error.ErrorCode.*;
import static com.gurda.categorizer.domain.enums.Category.*;
import static com.gurda.categorizer.domain.enums.TransactionStatus.COMPLETED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.repository.CardRepository;
import com.gurda.categorizer.domain.repository.TransactionRepository;
import com.gurda.categorizer.exception.CategorizerException;

@ExtendWith(MockitoExtension.class)
class TransactionPersisterTest {

    @Mock
    CardRepository cardRepository;

    @Mock
    TransactionRepository transactionRepository;

    @Mock
    TransactionServiceObserver observer;

    @InjectMocks
    TransactionPersister persister;

    @Test
    void shouldDebitCardAndReturnCompletedTransactionwhenCardIsValid() {
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("1000.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));
        when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Transaction result = persister.persist(cardId, "Lidl", new BigDecimal("150.00"), "PLN", GROCERIES);

        assertThat(result.getStatus()).isEqualTo(COMPLETED);
        assertThat(result.getCategory()).isEqualTo(GROCERIES);
        assertThat(result.getMerchantName()).isEqualTo("Lidl");
        assertThat(card.getBalance()).isEqualByComparingTo(new BigDecimal("850.00"));
        verifyNoInteractions(observer);
    }

    @Test
    void shouldSaveTransactionWithCorrectFieldswhenCardIsValid() {
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("500.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));
        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
        when(transactionRepository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));

        persister.persist(cardId, "Biedronka", new BigDecimal("99.99"), "PLN", GROCERIES);

        Transaction saved = captor.getValue();
        assertThat(saved.getMerchantName()).isEqualTo("Biedronka");
        assertThat(saved.getAmount()).isEqualByComparingTo(new BigDecimal("99.99"));
        assertThat(saved.getCurrency()).isEqualTo("PLN");
        assertThat(saved.getCategory()).isEqualTo(GROCERIES);
    }

    @Test
    void shouldThrowCardNotFoundwhenCardDoesNotExist() {
        UUID cardId = UUID.randomUUID();
        when(cardRepository.findById(cardId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> persister.persist(cardId, "Merchant", new BigDecimal("10.00"), "PLN", OTHER))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex ->
                        assertThat(((CategorizerException) ex).getErrorCode()).isEqualTo(CARD_NOT_FOUND));
    }

    @Test
    void shouldThrowCardBlockedwhenCardIsBlocked() {
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("1000.00"));
        card.block();
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        assertThatThrownBy(() -> persister.persist(cardId, "Merchant", new BigDecimal("10.00"), "PLN", OTHER))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex ->
                        assertThat(((CategorizerException) ex).getErrorCode()).isEqualTo(CARD_BLOCKED));
    }

    @Test
    void shouldThrowCurrencyMismatchwhenCurrencyDiffers() {
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("1000.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        assertThatThrownBy(() -> persister.persist(cardId, "Merchant", new BigDecimal("10.00"), "EUR", OTHER))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex ->
                        assertThat(((CategorizerException) ex).getErrorCode()).isEqualTo(CURRENCY_MISMATCH));
    }

    @Test
    void shouldThrowInsufficientFundswhenBalanceTooLow() {
        UUID cardId = UUID.randomUUID();
        Card card = activeCard(cardId, "PLN", new BigDecimal("50.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        assertThatThrownBy(() -> persister.persist(cardId, "Merchant", new BigDecimal("100.00"), "PLN", OTHER))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex ->
                        assertThat(((CategorizerException) ex).getErrorCode()).isEqualTo(INSUFFICIENT_FUNDS));
    }

    private Card activeCard(UUID cardId, String currency, BigDecimal balance) {
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 1234", currency, balance);
        ReflectionTestUtils.setField(card, "id", cardId);
        return card;
    }
}
