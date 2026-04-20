package com.gurda.categorizer.service.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.gurda.categorizer.api.request.CreateTransactionRequest;
import com.gurda.categorizer.api.response.PagedResponse;
import com.gurda.categorizer.api.response.TransactionResponse;

public interface TransactionService {
    TransactionResponse createTransaction(CreateTransactionRequest request);

    TransactionResponse getTransaction(UUID transactionId);

    PagedResponse<TransactionResponse> listTransactions(
            UUID cardId,
            String category,
            String status,
            Instant from,
            Instant to,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            int page,
            int size,
            String sort);
}
