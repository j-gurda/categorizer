package com.gurda.categorizer.controller;

import com.gurda.categorizer.api.request.CreateTransactionRequest;
import com.gurda.categorizer.api.response.PagedResponse;
import com.gurda.categorizer.api.response.TransactionResponse;
import com.gurda.categorizer.service.transaction.TransactionService;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/transactions")
class TransactionController {

    private final TransactionService transactionService;

    TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    /**
     * POST /api/v1/transactions
     * Executes the split-phase flow:
     * Phase 1 (read-only TX): card validation.
     * Phase 2 (no TX): Redis cache + OpenRouter AI categorization.
     * Phase 3 (write TX + retry): debit card, persist transaction.
     * The response includes {@code metadata.categorySource} — {@code AI}, {@code CACHE},
     * or {@code FALLBACK}.
     */
    @PostMapping
    ResponseEntity<TransactionResponse> createTransaction(
            @Valid @RequestBody CreateTransactionRequest request) {
        TransactionResponse response = transactionService.createTransaction(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    /**
     * GET /api/v1/transactions/{transactionId}
     */
    @GetMapping("/{transactionId}")
    ResponseEntity<TransactionResponse> getTransaction(@PathVariable UUID transactionId) {
        return ResponseEntity.ok(transactionService.getTransaction(transactionId));
    }

    /**
     * GET /api/v1/transactions
     * {@code cardId} is required — avoids expensive cross-card full-table scans.
     * Optional filters: category, status, from, to, minAmount, maxAmount.
     * Page size capped at 100.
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
            @RequestParam(defaultValue = "0")  @Min(0)         int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "createdAt,desc")     String sort) {
        return ResponseEntity.ok(transactionService.listTransactions(
                cardId, category, status, from, to, minAmount, maxAmount, page, size, sort));
    }
}
