package com.gurda.categorizer.service.transaction;

import com.gurda.categorizer.api.request.CreateTransactionRequest;
import com.gurda.categorizer.api.response.PagedResponse;
import com.gurda.categorizer.api.response.TransactionResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface TransactionService {
    TransactionResponse createTransaction(CreateTransactionRequest request);
    TransactionResponse getTransaction(UUID transactionId);
    PagedResponse<TransactionResponse> listTransactions(
            UUID cardId,
            String category, String status,
            Instant from, Instant to,
            BigDecimal minAmount, BigDecimal maxAmount,
            int page, int size, String sort);
}
