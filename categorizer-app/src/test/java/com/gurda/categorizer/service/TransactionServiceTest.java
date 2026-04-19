package com.gurda.categorizer.service;

import com.gurda.categorizer.api.error.ErrorCode;
import com.gurda.categorizer.api.request.CreateTransactionRequest;
import com.gurda.categorizer.api.response.PagedResponse;
import com.gurda.categorizer.api.response.TransactionResponse;
import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.enums.TransactionStatus;

import static com.gurda.categorizer.api.error.ErrorCode.*;
import static com.gurda.categorizer.domain.enums.Category.*;
import static com.gurda.categorizer.domain.enums.TransactionStatus.COMPLETED;
import static com.gurda.categorizer.service.CategorizationResult.fallback;
import static com.gurda.categorizer.service.CategorizationResult.fromAi;
import com.gurda.categorizer.domain.repository.CardRepository;
import com.gurda.categorizer.domain.repository.TransactionRepository;
import com.gurda.categorizer.exception.CategorizerException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock CardService cardService;
    @Mock CategorizationService categorizationService;
    @Mock TransactionPersister transactionPersister;
    @Mock TransactionRepository transactionRepository;
    @Mock CardRepository cardRepository;

    @InjectMocks TransactionService service;

    // ── createTransaction ─────────────────────────────────────────────────────

    @Test
    void shouldExecuteAllThreePhases_whenCreatingTransaction() {
        // given
        UUID cardId = UUID.randomUUID();
        var request = new CreateTransactionRequest(
                cardId, "Lidl", new BigDecimal("50.00"), "PLN");

        CategorizationResult categResult = fromAi(GROCERIES);
        when(categorizationService.categorize("Lidl")).thenReturn(categResult);

        Transaction tx = buildTransaction(cardId, "Lidl", new BigDecimal("50.00"), "PLN",
                GROCERIES, COMPLETED);
        when(transactionPersister.persist(cardId, "Lidl", new BigDecimal("50.00"), "PLN",
                GROCERIES)).thenReturn(tx);

        // when
        TransactionResponse response = service.createTransaction(request);

        // then
        verify(cardService).validateForTransaction(cardId, new BigDecimal("50.00"), "PLN");
        verify(categorizationService).categorize("Lidl");
        verify(transactionPersister).persist(cardId, "Lidl", new BigDecimal("50.00"), "PLN",
                GROCERIES);

        assertThat(response.category()).isEqualTo("GROCERIES");
        assertThat(response.status()).isEqualTo("COMPLETED");
        assertThat(response.metadata()).isNotNull();
        assertThat(response.metadata().categorySource()).isEqualTo("AI");
    }

    @Test
    void shouldPropagatePhaseOneFailure_whenCardValidationFails() {
        // given
        UUID cardId = UUID.randomUUID();
        var request = new CreateTransactionRequest(
                cardId, "Lidl", new BigDecimal("50.00"), "PLN");
        org.mockito.Mockito.doThrow(
                new CategorizerException(INSUFFICIENT_FUNDS, "not enough",
                        new com.gurda.categorizer.exception.UserMessage("Insufficient funds.")))
                .when(cardService).validateForTransaction(any(), any(), any());

        // when / then
        assertThatThrownBy(() -> service.createTransaction(request))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(INSUFFICIENT_FUNDS));
    }

    @Test
    void shouldUseFallbackCategory_whenCategorizationReturnsOther() {
        // given
        UUID cardId = UUID.randomUUID();
        var request = new CreateTransactionRequest(
                cardId, "UnknownShop", new BigDecimal("10.00"), "PLN");

        when(categorizationService.categorize("UnknownShop"))
                .thenReturn(fallback());

        Transaction tx = buildTransaction(cardId, "UnknownShop", new BigDecimal("10.00"), "PLN",
                OTHER, COMPLETED);
        when(transactionPersister.persist(any(), any(), any(), any(), any())).thenReturn(tx);

        // when
        TransactionResponse response = service.createTransaction(request);

        // then
        assertThat(response.metadata().categorySource()).isEqualTo("FALLBACK");
        assertThat(response.category()).isEqualTo("OTHER");
    }

    // ── getTransaction ────────────────────────────────────────────────────────

    @Test
    void shouldGetTransaction_whenExists() {
        // given
        UUID txId = UUID.randomUUID();
        UUID cardId = UUID.randomUUID();
        Transaction tx = buildTransaction(cardId, "Biedronka", new BigDecimal("20.00"), "PLN",
                GROCERIES, COMPLETED);
        ReflectionTestUtils.setField(tx, "id", txId);
        when(transactionRepository.findById(txId)).thenReturn(Optional.of(tx));

        // when
        TransactionResponse response = service.getTransaction(txId);

        // then
        assertThat(response.id()).isEqualTo(txId);
        assertThat(response.merchantName()).isEqualTo("Biedronka");
        assertThat(response.metadata()).isNull();
    }

    @Test
    void shouldThrowTransactionNotFound_whenMissing() {
        // given
        UUID txId = UUID.randomUUID();
        when(transactionRepository.findById(txId)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> service.getTransaction(txId))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(TRANSACTION_NOT_FOUND));
    }

    // ── listTransactions ──────────────────────────────────────────────────────

    @Test
    void shouldListTransactions_whenCardExists() {
        // given
        UUID cardId = UUID.randomUUID();
        when(cardRepository.existsById(cardId)).thenReturn(true);
        Transaction tx = buildTransaction(cardId, "Carrefour", new BigDecimal("30.00"), "PLN",
                GROCERIES, COMPLETED);
        when(transactionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(tx)));

        // when
        PagedResponse<TransactionResponse> page = service.listTransactions(
                cardId, null, null, null, null, null, null, 0, 20, "createdAt,desc");

        // then
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().merchantName()).isEqualTo("Carrefour");
    }

    @Test
    void shouldThrowCardNotFound_whenCardMissingForListing() {
        // given
        UUID cardId = UUID.randomUUID();
        when(cardRepository.existsById(cardId)).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> service.listTransactions(
                cardId, null, null, null, null, null, null, 0, 20, "createdAt,desc"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(CARD_NOT_FOUND));
    }

    @Test
    void shouldThrowInvalidInput_whenCategoryParamIsGarbage() {
        // given
        UUID cardId = UUID.randomUUID();
        when(cardRepository.existsById(cardId)).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> service.listTransactions(
                cardId, "NOT_A_REAL_CATEGORY", null, null, null, null, null, 0, 20, "createdAt,desc"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(INVALID_INPUT));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Transaction buildTransaction(UUID cardId,
                                         String merchantName, BigDecimal amount,
                                         String currency, Category category,
                                         TransactionStatus status) {
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 1234", currency, new BigDecimal("1000.00"));
        ReflectionTestUtils.setField(card, "id", cardId);
        Transaction tx = new Transaction(card, merchantName, amount, currency, category);
        if (status == COMPLETED) tx.complete();
        return tx;
    }
}
