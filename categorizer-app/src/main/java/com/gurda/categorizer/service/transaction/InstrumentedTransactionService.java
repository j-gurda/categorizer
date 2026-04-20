package com.gurda.categorizer.service.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import com.gurda.categorizer.api.request.CreateTransactionRequest;
import com.gurda.categorizer.api.response.PagedResponse;
import com.gurda.categorizer.api.response.TransactionResponse;
import com.gurda.categorizer.service.instrumentation.ServiceTimer;

import lombok.RequiredArgsConstructor;

@Service
@Primary
@RequiredArgsConstructor
class InstrumentedTransactionService implements TransactionService {

    private static final String SERVICE = "TransactionService";

    @Qualifier("defaultTransactionService")
    private final TransactionService delegate;

    private final ServiceTimer timer;

    @Override
    public TransactionResponse createTransaction(CreateTransactionRequest request) {
        return timer.record(SERVICE, "createTransaction", () -> delegate.createTransaction(request));
    }

    @Override
    public TransactionResponse getTransaction(UUID transactionId) {
        return timer.record(SERVICE, "getTransaction", () -> delegate.getTransaction(transactionId));
    }

    @Override
    public PagedResponse<TransactionResponse> listTransactions(
            UUID cardId,
            String category,
            String status,
            Instant from,
            Instant to,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            int page,
            int size,
            String sort) {
        return timer.record(
                SERVICE,
                "listTransactions",
                () -> delegate.listTransactions(
                        cardId, category, status, from, to, minAmount, maxAmount, page, size, sort));
    }
}
