package com.zilch.categorizer.controller;

import com.zilch.categorizer.api.request.CreateTransactionRequest;
import com.zilch.categorizer.api.response.PagedResponse;
import com.zilch.categorizer.api.response.TransactionResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/transactions")
class TransactionController {

    /**
     * POST /api/v1/transactions
     * <p>Executes the split-phase transaction flow:
     * <ol>
     *   <li>Pre-validation (read-only TX): card exists, ACTIVE, currency match, sufficient balance</li>
     *   <li>Categorization (no TX): Redis cache lookup → OpenRouter AI → fallback OTHER</li>
     *   <li>Persistence (short write TX): re-validate, update balance, insert transaction</li>
     * </ol>
     * The response includes {@code metadata.categorySource} — {@code AI}, {@code CACHE},
     * or {@code FALLBACK} — to indicate how the category was resolved.
     */
    @PostMapping
    ResponseEntity<TransactionResponse> createTransaction(
            @Valid @RequestBody CreateTransactionRequest request) {
        // TODO: delegate to TransactionService (split-phase coordinator)
        return ResponseEntity.status(501).build();
    }

    /**
     * GET /api/v1/transactions/{transactionId}
     */
    @GetMapping("/{transactionId}")
    ResponseEntity<TransactionResponse> getTransaction(@PathVariable UUID transactionId) {
        // TODO: delegate to TransactionService
        return ResponseEntity.status(501).build();
    }

    /**
     * GET /api/v1/transactions
     * <p>{@code cardId} is required — avoids expensive cross-card full-table scans.
     * Optional filters: category, status, from, to, minAmount, maxAmount.
     * Page size is capped at 100 to protect against runaway queries.
     */
    @GetMapping
    ResponseEntity<PagedResponse<TransactionResponse>> listTransactions(
            @RequestParam UUID cardId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        // TODO: delegate to TransactionService
        return ResponseEntity.status(501).build();
    }
}
