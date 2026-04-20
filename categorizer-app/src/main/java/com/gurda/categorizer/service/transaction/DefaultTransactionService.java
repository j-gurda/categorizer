package com.gurda.categorizer.service.transaction;

import com.gurda.categorizer.api.request.CreateTransactionRequest;

import static com.gurda.categorizer.api.error.ErrorCode.CARD_NOT_FOUND;
import static com.gurda.categorizer.api.error.ErrorCode.INVALID_INPUT;
import static com.gurda.categorizer.api.error.ErrorCode.TRANSACTION_NOT_FOUND;
import com.gurda.categorizer.api.response.PagedResponse;
import com.gurda.categorizer.api.response.TransactionResponse;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.enums.TransactionStatus;
import com.gurda.categorizer.domain.repository.CardRepository;
import com.gurda.categorizer.domain.repository.TransactionRepository;
import com.gurda.categorizer.domain.specification.TransactionSpecification;
import com.gurda.categorizer.exception.CategorizerException;
import com.gurda.categorizer.exception.UserMessage;
import com.gurda.categorizer.service.card.CardService;
import com.gurda.categorizer.service.categorization.CategorizationResult;
import com.gurda.categorizer.service.categorization.CategorizationService;
import com.gurda.categorizer.service.categorization.CategorizationSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Coordinates the three-phase transaction flow and handles read operations.
 *
 * <h3>Split-phase design rationale</h3>
 * <ul>
 *   <li><b>Phase 1</b> (read-only TX via {@link CardService}) — early rejection without
 *       holding a write lock.</li>
 *   <li><b>Phase 2</b> (no TX via {@link CategorizationService}) — external I/O (Redis + AI)
 *       never runs inside a DB transaction.</li>
 *   <li><b>Phase 3</b> (write TX via {@link TransactionPersister}) — short, retryable write
 *       that re-validates before committing.</li>
 * </ul>
 */
@Slf4j
@Service("defaultTransactionService")
@RequiredArgsConstructor
class DefaultTransactionService implements TransactionService {

    private final CardService cardService;
    private final CategorizationService categorizationService;
    private final TransactionPersister transactionPersister;
    private final TransactionRepository transactionRepository;
    private final CardRepository cardRepository;

    // ── Commands ──────────────────────────────────────────────────────────────

    @Override
    public TransactionResponse createTransaction(CreateTransactionRequest request) {
        // Phase 1 — read-only TX: validate card is usable
        cardService.validateForTransaction(
                request.cardId(), request.amount(), request.currency());

        // Phase 2 — no TX: resolve category via Redis + AI (never blocks DB connection)
        CategorizationResult result = categorizationService.categorize(request.merchantName());

        // Phase 3 — write TX + @Retryable: debit card, persist transaction
        Transaction transaction = transactionPersister.persist(
                request.cardId(), request.merchantName(),
                request.amount(), request.currency(),
                result.category());

        log.info("Transaction created: id={}, cardId={}, merchant={}, amount={}, category={}, source={}",
                transaction.getId(), request.cardId(), request.merchantName(),
                request.amount(), result.category(), result.source());

        return toResponse(transaction, result.source());
    }

    // ── Queries ───────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(UUID transactionId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new CategorizerException(
                        TRANSACTION_NOT_FOUND,
                        "Transaction not found: " + transactionId,
                        new UserMessage("Transaction not found.")
                ));
        return toResponse(transaction, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TransactionResponse> listTransactions(
            UUID cardId,
            String category, String status,
            Instant from, Instant to,
            BigDecimal minAmount, BigDecimal maxAmount,
            int page, int size, String sort) {

        if (!cardRepository.existsById(cardId)) {
            throw new CategorizerException(
                    CARD_NOT_FOUND,
                    "Card not found for listing: " + cardId,
                    new UserMessage("Card not found.")
            );
        }

        Category categoryEnum         = parseEnum(category, Category.class, "category");
        TransactionStatus statusEnum  = parseEnum(status, TransactionStatus.class, "status");

        Specification<Transaction> spec = TransactionSpecification.buildFilter(
                cardId, categoryEnum, statusEnum, from, to, minAmount, maxAmount);

        Pageable pageable      = PageRequest.of(page, size, parseSort(sort));
        Page<Transaction> pageResult = transactionRepository.findAll(spec, pageable);

        List<TransactionResponse> content = pageResult.getContent().stream()
                .map(t -> toResponse(t, null))
                .toList();

        return new PagedResponse<>(
                content,
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages(),
                pageResult.isLast()
        );
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private TransactionResponse toResponse(Transaction transaction, CategorizationSource categorySource) {
        TransactionResponse.Metadata metadata =
                categorySource != null ? new TransactionResponse.Metadata(categorySource.name()) : null;
        return new TransactionResponse(
                transaction.getId(),
                transaction.getCard().getId(),
                transaction.getMerchantName(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getCategory().name(),
                transaction.getStatus().name(),
                transaction.getCreatedAt(),
                metadata
        );
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static <E extends Enum<E>> E parseEnum(String value, Class<E> type, String fieldName) {
        if (value == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CategorizerException(
                    INVALID_INPUT,
                    "Invalid " + fieldName + ": " + value,
                    new UserMessage("Invalid " + fieldName + " value: " + value)
            );
        }
    }

    private static Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sort.split(",", 2);
        Sort.Direction dir = parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim())
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        return Sort.by(dir, parts[0].trim());
    }
}
