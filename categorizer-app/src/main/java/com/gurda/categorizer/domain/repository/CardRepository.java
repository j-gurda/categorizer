package com.gurda.categorizer.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gurda.categorizer.domain.entity.Card;

public interface CardRepository extends JpaRepository<Card, UUID> {

    List<Card> findByUserId(UUID userId);

    /** Ownership check — prevents one user from accessing another user's card. */
    Optional<Card> findByIdAndUserId(UUID id, UUID userId);
}
