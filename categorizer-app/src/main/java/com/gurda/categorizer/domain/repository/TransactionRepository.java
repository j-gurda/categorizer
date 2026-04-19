package com.gurda.categorizer.domain.repository;

import com.gurda.categorizer.domain.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository
        extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    /** Ownership check — ensures the transaction belongs to the given card. */
    Optional<Transaction> findByIdAndCardId(UUID id, UUID cardId);

    /**
     * Returns all COMPLETED transactions for a user across all their cards,
     * filtered by currency and an optional date range.
     * Null {@code from}/{@code to} means unbounded on that side.
     */
    @Query("""
            SELECT t FROM Transaction t
            JOIN FETCH t.card c
            WHERE c.user.id  = :userId
              AND t.status   = com.gurda.categorizer.domain.enums.TransactionStatus.COMPLETED
              AND t.currency = :currency
              AND (:from IS NULL OR t.createdAt >= :from)
              AND (:to   IS NULL OR t.createdAt <= :to)
            """)
    List<Transaction> findCompletedByUserIdInRange(
            @Param("userId")   UUID    userId,
            @Param("from")     @Nullable Instant from,
            @Param("to")       @Nullable Instant to,
            @Param("currency") String  currency
    );
}
