package com.gurda.categorizer.domain.repository;

import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.enums.TransactionStatus;
import com.gurda.categorizer.domain.specification.TransactionSpecification;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionRepositoryTest extends RepositoryTestBase {

    @Autowired TransactionRepository txRepo;
    @Autowired CardRepository        cardRepo;
    @Autowired UserRepository        userRepo;
    @Autowired EntityManager         em;

    private Card testCard;

    @BeforeEach
    void setUp() {
        var user = userRepo.saveAndFlush(new User("TxOwner", "tx-owner@repo-test.com"));
        testCard = cardRepo.saveAndFlush(new Card(user, "**** 0000", "PLN", BigDecimal.valueOf(9_999)));
    }

    // ── findByIdAndCardId (ownership check) ───────────────────────────────────

    @Test
    void shouldReturnTransaction_whenIdAndCardIdMatch() {
        // given
        var saved = saveAndClear(new Transaction(testCard, "Biedronka", bd("50"), "PLN", Category.GROCERIES));

        // when
        var found = txRepo.findByIdAndCardId(saved.getId(), testCard.getId());

        // then
        assertThat(found).isPresent();
        assertThat(found.get().getMerchantName()).isEqualTo("Biedronka");
    }

    @Test
    void shouldReturnEmpty_whenCardIdDoesNotMatch() {
        // given
        var otherUser = userRepo.saveAndFlush(new User("OtherOwner", "other-owner@repo-test.com"));
        var otherCard = cardRepo.saveAndFlush(new Card(otherUser, "**** 1111", "PLN", BigDecimal.TEN));
        var tx = saveAndClear(new Transaction(testCard, "Starbucks", bd("25"), "PLN", Category.DINING));

        // when — querying with a different card's id
        var found = txRepo.findByIdAndCardId(tx.getId(), otherCard.getId());

        // then
        assertThat(found).isEmpty();
    }

    // ── state transitions ─────────────────────────────────────────────────────

    @Test
    void shouldPersistCompletedStatus_whenCompleteCalled() {
        // given
        var tx = saveAndClear(new Transaction(testCard, "Netflix", bd("45"), "PLN", Category.ENTERTAINMENT));
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.PENDING);

        // when
        var managed = txRepo.findById(tx.getId()).orElseThrow();
        managed.complete();
        em.flush();
        em.clear();

        // then
        assertThat(txRepo.findById(tx.getId()).orElseThrow().getStatus())
                .isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    void shouldPersistFailedStatus_whenFailCalled() {
        // given
        var tx = saveAndClear(new Transaction(testCard, "Zalando", bd("200"), "PLN", Category.SHOPPING));

        // when
        var managed = txRepo.findById(tx.getId()).orElseThrow();
        managed.fail();
        em.flush();
        em.clear();

        // then
        assertThat(txRepo.findById(tx.getId()).orElseThrow().getStatus())
                .isEqualTo(TransactionStatus.FAILED);
    }

    // ── Specification: cardId filter (mandatory) ──────────────────────────────

    @Test
    void shouldReturnOnlyCardTransactions_whenFilteredByCardId() {
        // given
        var otherUser = userRepo.saveAndFlush(new User("Other2", "other2@repo-test.com"));
        var otherCard = cardRepo.saveAndFlush(new Card(otherUser, "**** 2222", "PLN", BigDecimal.TEN));

        save(new Transaction(testCard,  "Lidl",    bd("60"), "PLN", Category.GROCERIES));
        save(new Transaction(otherCard, "Żabka",   bd("15"), "PLN", Category.GROCERIES));
        em.flush();
        em.clear();

        var spec = TransactionSpecification.buildFilter(
                testCard.getId(), null, null, null, null, null, null);

        // when
        var results = txRepo.findAll(spec);

        // then — only the transaction on testCard is returned
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().getMerchantName()).isEqualTo("Lidl");
    }

    // ── Specification: category filter ────────────────────────────────────────

    @Test
    void shouldReturnFilteredTransactions_whenCategorySpecified() {
        // given
        save(new Transaction(testCard, "Biedronka", bd("80"), "PLN", Category.GROCERIES));
        save(new Transaction(testCard, "Uber",      bd("30"), "PLN", Category.TRANSPORT));
        em.flush();
        em.clear();

        var spec = TransactionSpecification.buildFilter(
                testCard.getId(), Category.GROCERIES, null, null, null, null, null);

        // when
        var results = txRepo.findAll(spec);

        // then
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().getCategory()).isEqualTo(Category.GROCERIES);
    }

    // ── Specification: status filter ──────────────────────────────────────────

    @Test
    void shouldReturnFilteredTransactions_whenStatusSpecified() {
        // given
        var pending   = save(new Transaction(testCard, "PendingMerchant",   bd("10"), "PLN", Category.OTHER));
        var completed = save(new Transaction(testCard, "CompletedMerchant", bd("20"), "PLN", Category.OTHER));
        em.flush();

        txRepo.findById(completed.getId()).orElseThrow().complete();
        em.flush();
        em.clear();

        var spec = TransactionSpecification.buildFilter(
                testCard.getId(), null, TransactionStatus.COMPLETED, null, null, null, null);

        // when
        var results = txRepo.findAll(spec);

        // then
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().getMerchantName()).isEqualTo("CompletedMerchant");
    }

    // ── Specification: amount range ───────────────────────────────────────────

    @Test
    void shouldReturnFilteredTransactions_whenAmountRangeSpecified() {
        // given
        save(new Transaction(testCard, "Cheap",      bd("10"),  "PLN", Category.OTHER));
        save(new Transaction(testCard, "Medium",     bd("100"), "PLN", Category.OTHER));
        save(new Transaction(testCard, "Expensive",  bd("500"), "PLN", Category.OTHER));
        em.flush();
        em.clear();

        var spec = TransactionSpecification.buildFilter(
                testCard.getId(), null, null, null, null, bd("50"), bd("200"));

        // when
        var results = txRepo.findAll(spec);

        // then — only "Medium" falls in [50, 200]
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().getMerchantName()).isEqualTo("Medium");
    }

    // ── Specification: date range ─────────────────────────────────────────────

    @Test
    void shouldReturnFilteredTransactions_whenDateRangeSpecified() {
        // given — transactions are created with @CreationTimestamp (now), so they all
        // fall in the same second; we filter with a future "from" to get an empty result
        save(new Transaction(testCard, "OldTx", bd("50"), "PLN", Category.OTHER));
        em.flush();
        em.clear();

        Instant futureFrom = Instant.now().plus(1, ChronoUnit.HOURS);
        var spec = TransactionSpecification.buildFilter(
                testCard.getId(), null, null, futureFrom, null, null, null);

        // when
        var results = txRepo.findAll(spec);

        // then — no transactions fall after "now + 1h"
        assertThat(results).isEmpty();
    }

    // ── Specification: combined filters + pagination ──────────────────────────

    @Test
    void shouldReturnPagedResults_whenMultipleFiltersAndPaginationApplied() {
        // given — 3 GROCERIES, 1 DINING; we page GROCERIES with size=2
        for (int i = 1; i <= 3; i++) {
            save(new Transaction(testCard, "Grocery #" + i, bd(String.valueOf(i * 10)), "PLN", Category.GROCERIES));
        }
        save(new Transaction(testCard, "Cafe", bd("25"), "PLN", Category.DINING));
        em.flush();
        em.clear();

        var spec     = TransactionSpecification.buildFilter(
                testCard.getId(), Category.GROCERIES, null, null, null, null, null);
        var pageable = PageRequest.of(0, 2, Sort.by("amount").ascending());

        // when
        Page<Transaction> page = txRepo.findAll(spec, pageable);

        // then
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getContent()).extracting(Transaction::getCategory)
                .containsOnly(Category.GROCERIES);
        // ascending sort by amount: first page should have the two cheapest
        assertThat(page.getContent().get(0).getAmount()).isEqualByComparingTo("10");
        assertThat(page.getContent().get(1).getAmount()).isEqualByComparingTo("20");
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Transaction save(Transaction tx) {
        return txRepo.save(tx);
    }

    private Transaction saveAndClear(Transaction tx) {
        var saved = txRepo.saveAndFlush(tx);
        em.clear();
        return saved;
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
