package com.gurda.categorizer.domain.repository;

import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.enums.CardStatus;

import static com.gurda.categorizer.domain.enums.CardStatus.ACTIVE;
import static com.gurda.categorizer.domain.enums.CardStatus.BLOCKED;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CardRepositoryTest extends RepositoryTestBase {

    @Autowired CardRepository cardRepo;
    @Autowired UserRepository userRepo;
    @Autowired EntityManager  em;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = userRepo.saveAndFlush(new User("TestOwner", "card-owner@repo-test.com"));
    }

    // ── findByUserId ──────────────────────────────────────────────────────────

    @Test
    void shouldReturnAllCards_whenUserHasMultipleCards() {
        // given
        cardRepo.saveAndFlush(new Card(testUser, "**** 0001", "PLN", BigDecimal.valueOf(500)));
        cardRepo.saveAndFlush(new Card(testUser, "**** 0002", "GBP", BigDecimal.valueOf(200)));
        em.clear();

        // when
        var cards = cardRepo.findByUserId(testUser.getId());

        // then
        assertThat(cards).hasSize(2);
        assertThat(cards).extracting(Card::getCurrency).containsExactlyInAnyOrder("PLN", "GBP");
    }

    @Test
    void shouldReturnEmptyList_whenUserHasNoCards() {
        // given — testUser exists but has no cards

        // when
        var cards = cardRepo.findByUserId(testUser.getId());

        // then
        assertThat(cards).isEmpty();
    }

    // ── findByIdAndUserId (ownership check) ───────────────────────────────────

    @Test
    void shouldReturnCard_whenIdAndOwnerMatch() {
        // given
        var saved = cardRepo.saveAndFlush(new Card(testUser, "**** 1234", "PLN", BigDecimal.TEN));
        em.clear();

        // when
        var found = cardRepo.findByIdAndUserId(saved.getId(), testUser.getId());

        // then
        assertThat(found).isPresent();
        assertThat(found.get().getCardNumberMasked()).isEqualTo("**** 1234");
    }

    @Test
    void shouldReturnEmpty_whenOwnerDoesNotMatch() {
        // given
        var otherUser = userRepo.saveAndFlush(new User("Other", "other@repo-test.com"));
        var card = cardRepo.saveAndFlush(new Card(testUser, "**** 9999", "PLN", BigDecimal.TEN));
        em.clear();

        // when — querying with a different user's id
        var found = cardRepo.findByIdAndUserId(card.getId(), otherUser.getId());

        // then
        assertThat(found).isEmpty();
    }

    // ── @Version optimistic locking ───────────────────────────────────────────

    @Test
    void shouldIncrementVersion_whenCardDebited() {
        // given
        var card = cardRepo.saveAndFlush(
                new Card(testUser, "**** 5555", "PLN", BigDecimal.valueOf(1000)));
        assertThat(card.getVersion()).isEqualTo(0L);

        // when
        card.debit(BigDecimal.valueOf(100));
        em.flush();
        em.clear();

        // then
        var reloaded = cardRepo.findById(card.getId()).orElseThrow();
        assertThat(reloaded.getVersion()).isEqualTo(1L);
        assertThat(reloaded.getBalance()).isEqualByComparingTo("900.00");
    }

    // ── block() state transition ──────────────────────────────────────────────

    @Test
    void shouldPersistBlockedStatus_whenBlockCalled() {
        // given
        var card = cardRepo.saveAndFlush(
                new Card(testUser, "**** 7777", "PLN", BigDecimal.valueOf(300)));
        assertThat(card.getStatus()).isEqualTo(ACTIVE);

        // when
        card.block();
        em.flush();
        em.clear();

        // then
        var reloaded = cardRepo.findById(card.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(BLOCKED);
    }
}
