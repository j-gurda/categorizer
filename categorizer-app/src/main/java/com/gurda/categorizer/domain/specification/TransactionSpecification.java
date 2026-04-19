package com.gurda.categorizer.domain.specification;

import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.enums.TransactionStatus;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Static factory for {@link Specification}&lt;{@link Transaction}&gt; predicates.
 * <p>
 * Each method returns an independent predicate that can be composed with
 * {@link Specification#and}. No {@code default} case — all filtering decisions
 * are explicit at the call site via {@link #buildFilter}.
 * <p>
 * Using a pure utility class (no Spring bean) keeps specifications stateless
 * and easily testable without a Spring context.
 */
public final class TransactionSpecification {

    private TransactionSpecification() {}

    // ── Individual predicates ─────────────────────────────────────────────────

    public static Specification<Transaction> withCardId(UUID cardId) {
        return (root, query, cb) ->
                cb.equal(root.get("card").get("id"), cardId);
    }

    public static Specification<Transaction> withCategory(Category category) {
        return (root, query, cb) ->
                cb.equal(root.get("category"), category);
    }

    public static Specification<Transaction> withStatus(TransactionStatus status) {
        return (root, query, cb) ->
                cb.equal(root.get("status"), status);
    }

    public static Specification<Transaction> withDateFrom(Instant from) {
        return (root, query, cb) ->
                cb.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    public static Specification<Transaction> withDateTo(Instant to) {
        return (root, query, cb) ->
                cb.lessThanOrEqualTo(root.get("createdAt"), to);
    }

    public static Specification<Transaction> withMinAmount(BigDecimal min) {
        return (root, query, cb) ->
                cb.greaterThanOrEqualTo(root.get("amount"), min);
    }

    public static Specification<Transaction> withMaxAmount(BigDecimal max) {
        return (root, query, cb) ->
                cb.lessThanOrEqualTo(root.get("amount"), max);
    }

    // ── Composite builder ─────────────────────────────────────────────────────

    /**
     * Builds a composite filter. {@code cardId} is mandatory — all other
     * parameters are ignored when {@code null}.
     */
    public static Specification<Transaction> buildFilter(
            UUID cardId,
            Category category,
            TransactionStatus status,
            Instant from,
            Instant to,
            BigDecimal minAmount,
            BigDecimal maxAmount) {

        Specification<Transaction> spec = withCardId(cardId);
        if (category  != null) spec = spec.and(withCategory(category));
        if (status    != null) spec = spec.and(withStatus(status));
        if (from      != null) spec = spec.and(withDateFrom(from));
        if (to        != null) spec = spec.and(withDateTo(to));
        if (minAmount != null) spec = spec.and(withMinAmount(minAmount));
        if (maxAmount != null) spec = spec.and(withMaxAmount(maxAmount));
        return spec;
    }
}
