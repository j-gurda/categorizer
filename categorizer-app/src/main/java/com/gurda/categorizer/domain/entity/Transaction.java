package com.gurda.categorizer.domain.entity;

import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.enums.TransactionStatus;

import static com.gurda.categorizer.domain.enums.TransactionStatus.COMPLETED;
import static com.gurda.categorizer.domain.enums.TransactionStatus.PENDING;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transactions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_id", nullable = false, updatable = false)
    private Card card;

    @Column(name = "merchant_name", nullable = false, length = 200)
    private String merchantName;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TransactionStatus status;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Transaction(Card card, String merchantName, BigDecimal amount,
                       String currency, Category category) {
        this.card         = card;
        this.merchantName = merchantName;
        this.amount       = amount;
        this.currency     = currency;
        this.category     = category;
        this.status       = PENDING;
    }

    // ── Domain state transitions ──────────────────────────────────────────────

    public void complete() { this.status = COMPLETED; }
}
