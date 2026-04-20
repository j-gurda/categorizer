package com.gurda.categorizer.service.transaction;

import static com.gurda.categorizer.api.error.ErrorCode.*;
import static com.gurda.categorizer.domain.enums.Category.*;
import static com.gurda.categorizer.domain.enums.TransactionStatus.COMPLETED;
import static com.gurda.categorizer.service.categorization.CategorizationResult.fallback;
import static com.gurda.categorizer.service.categorization.CategorizationResult.fromAi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import com.gurda.categorizer.api.request.CreateTransactionRequest;
import com.gurda.categorizer.api.response.PagedResponse;
import com.gurda.categorizer.api.response.TransactionResponse;
import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.enums.TransactionStatus;
import com.gurda.categorizer.domain.repository.CardRepository;
import com.gurda.categorizer.domain.repository.TransactionRepository;
import com.gurda.categorizer.exception.CategorizerException;
import com.gurda.categorizer.service.card.CardService;
import com.gurda.categorizer.service.categorization.CategorizationService;
import com.gurda.categorizer.service.categorization.CategorizationSource;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    CardService cardService;

    @Mock
    CategorizationService categorizationService;

    @Mock
    TransactionPersister transactionPersister;

    @Mock
    TransactionRepository transactionRepository;

    @Mock
    CardRepository cardRepository;

    @Mock
    TransactionServiceObserver observer;

    @InjectMocks
    DefaultTransactionService service;

    @Test
    void shouldExecuteAllThreePhaseswhenCreatingTransaction() {
        UUID cardId = UUID.randomUUID();
        var request = new CreateTransactionRequest(cardId, "Lidl", new BigDecimal("50.00"), "PLN");

        when(categorizationService.categorize("Lidl")).thenReturn(fromAi(GROCERIES));
        Transaction tx = buildTransaction(cardId, "Lidl", new BigDecimal("50.00"), "PLN", GROCERIES, COMPLETED);
        UUID txId = UUID.randomUUID();
        ReflectionTestUtils.setField(tx, "id", txId);
        when(transactionPersister.persist(cardId, "Lidl", new BigDecimal("50.00"), "PLN", GROCERIES))
                .thenReturn(tx);

        TransactionResponse response = service.createTransaction(request);

        verify(cardService).validateForTransaction(cardId, new BigDecimal("50.00"), "PLN");
        verify(categorizationService).categorize("Lidl");
        verify(transactionPersister).persist(cardId, "Lidl", new BigDecimal("50.00"), "PLN", GROCERIES);
        verify(observer)
                .onTransactionCreated(
                        eq(txId),
                        eq(cardId),
                        eq("Lidl"),
                        eq(new BigDecimal("50.00")),
                        eq(GROCERIES),
                        eq(CategorizationSource.AI));

        assertThat(response.category()).isEqualTo("GROCERIES");
        assertThat(response.status()).isEqualTo("COMPLETED");
        assertThat(response.metadata()).isNotNull();
        assertThat(response.metadata().categorySource()).isEqualTo("AI");
    }

    @Test
    void shouldPropagatePhaseOneFailurewhenCardValidationFails() {
        UUID cardId = UUID.randomUUID();
        var request = new CreateTransactionRequest(cardId, "Lidl", new BigDecimal("50.00"), "PLN");
        org.mockito.Mockito.doThrow(new CategorizerException(
                        INSUFFICIENT_FUNDS,
                        "not enough",
                        new com.gurda.categorizer.exception.UserMessage("Insufficient funds.")))
                .when(cardService)
                .validateForTransaction(any(), any(), any());

        assertThatThrownBy(() -> service.createTransaction(request))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex ->
                        assertThat(((CategorizerException) ex).getErrorCode()).isEqualTo(INSUFFICIENT_FUNDS));
        verifyNoInteractions(observer);
    }

    @Test
    void shouldUseFallbackCategorywhenCategorizationReturnsOther() {
        UUID cardId = UUID.randomUUID();
        var request = new CreateTransactionRequest(cardId, "UnknownShop", new BigDecimal("10.00"), "PLN");
        when(categorizationService.categorize("UnknownShop")).thenReturn(fallback());
        Transaction tx = buildTransaction(cardId, "UnknownShop", new BigDecimal("10.00"), "PLN", OTHER, COMPLETED);
        when(transactionPersister.persist(any(), any(), any(), any(), any())).thenReturn(tx);

        TransactionResponse response = service.createTransaction(request);

        assertThat(response.metadata().categorySource()).isEqualTo("FALLBACK");
        assertThat(response.category()).isEqualTo("OTHER");
        verify(observer)
                .onTransactionCreated(
                        any(),
                        eq(cardId),
                        eq("UnknownShop"),
                        eq(new BigDecimal("10.00")),
                        eq(OTHER),
                        eq(CategorizationSource.FALLBACK));
    }

    @Test
    void shouldGetTransactionwhenExists() {
        UUID txId = UUID.randomUUID();
        UUID cardId = UUID.randomUUID();
        Transaction tx = buildTransaction(cardId, "Biedronka", new BigDecimal("20.00"), "PLN", GROCERIES, COMPLETED);
        ReflectionTestUtils.setField(tx, "id", txId);
        when(transactionRepository.findById(txId)).thenReturn(Optional.of(tx));

        TransactionResponse response = service.getTransaction(txId);

        assertThat(response.id()).isEqualTo(txId);
        assertThat(response.merchantName()).isEqualTo("Biedronka");
        assertThat(response.metadata()).isNull();
    }

    @Test
    void shouldThrowTransactionNotFoundwhenMissing() {
        UUID txId = UUID.randomUUID();
        when(transactionRepository.findById(txId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTransaction(txId))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex ->
                        assertThat(((CategorizerException) ex).getErrorCode()).isEqualTo(TRANSACTION_NOT_FOUND));
    }

    @Test
    void shouldListTransactionswhenCardExists() {
        UUID cardId = UUID.randomUUID();
        when(cardRepository.existsById(cardId)).thenReturn(true);
        Transaction tx = buildTransaction(cardId, "Carrefour", new BigDecimal("30.00"), "PLN", GROCERIES, COMPLETED);
        when(transactionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(tx)));

        PagedResponse<TransactionResponse> page =
                service.listTransactions(cardId, null, null, null, null, null, null, 0, 20, "createdAt,desc");

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().merchantName()).isEqualTo("Carrefour");
    }

    @Test
    void shouldThrowCardNotFoundwhenCardMissingForListing() {
        UUID cardId = UUID.randomUUID();
        when(cardRepository.existsById(cardId)).thenReturn(false);

        assertThatThrownBy(() ->
                        service.listTransactions(cardId, null, null, null, null, null, null, 0, 20, "createdAt,desc"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex ->
                        assertThat(((CategorizerException) ex).getErrorCode()).isEqualTo(CARD_NOT_FOUND));
    }

    @Test
    void shouldThrowInvalidInputwhenCategoryParamIsGarbage() {
        UUID cardId = UUID.randomUUID();
        when(cardRepository.existsById(cardId)).thenReturn(true);

        assertThatThrownBy(() -> service.listTransactions(
                        cardId, "NOT_A_REAL_CATEGORY", null, null, null, null, null, 0, 20, "createdAt,desc"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex ->
                        assertThat(((CategorizerException) ex).getErrorCode()).isEqualTo(INVALID_INPUT));
    }

    private Transaction buildTransaction(
            UUID cardId,
            String merchantName,
            BigDecimal amount,
            String currency,
            Category category,
            TransactionStatus status) {
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 1234", currency, new BigDecimal("1000.00"));
        ReflectionTestUtils.setField(card, "id", cardId);
        Transaction tx = new Transaction(card, merchantName, amount, currency, category);
        if (status == COMPLETED) tx.complete();
        return tx;
    }
}
