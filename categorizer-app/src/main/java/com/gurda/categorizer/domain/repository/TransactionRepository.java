package com.gurda.categorizer.domain.repository;

import com.gurda.categorizer.domain.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository
        extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    /** Ownership check — ensures the transaction belongs to the given card. */
    Optional<Transaction> findByIdAndCardId(UUID id, UUID cardId);
}
