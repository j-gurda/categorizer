package com.gurda.categorizer.domain.entity;

import com.gurda.categorizer.domain.enums.CardStatus;

import static com.gurda.categorizer.domain.enums.CardStatus.ACTIVE;
import static com.gurda.categorizer.domain.enums.CardStatus.BLOCKED;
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
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cards")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Card {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "card_number_masked", nullable = false, length = 24)
    private String cardNumberMasked;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CardStatus status;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(nullable = false, length = 3)
    private String currency;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Card(User user, String cardNumberMasked, String currency, BigDecimal initialBalance) {
        this.user             = user;
        this.cardNumberMasked = cardNumberMasked;
        this.currency         = currency;
        this.balance          = initialBalance;
        this.status           = ACTIVE;
    }

    // ── Domain mutations ──────────────────────────────────────────────────────

    /** Subtracts {@code amount} from the balance. Caller must pre-validate sufficiency. */
    public void debit(BigDecimal amount) {
        this.balance = this.balance.subtract(amount);
    }

    public void block() {
        this.status = BLOCKED;
    }
}
