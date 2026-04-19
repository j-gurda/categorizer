package com.gurda.categorizer.service;

import com.gurda.categorizer.api.request.CreateUserRequest;

import static com.gurda.categorizer.api.error.ErrorCode.*;
import static com.gurda.categorizer.domain.enums.Category.DINING;
import static com.gurda.categorizer.domain.enums.Category.GROCERIES;
import com.gurda.categorizer.api.response.SpendingSummaryResponse;
import com.gurda.categorizer.api.response.UserResponse;
import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.repository.TransactionRepository;
import com.gurda.categorizer.domain.repository.UserRepository;
import com.gurda.categorizer.exception.CategorizerException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock TransactionRepository transactionRepository;

    @InjectMocks UserService userService;

    // ── createUser ────────────────────────────────────────────────────────────

    @Test
    void shouldCreateUser_whenEmailIsNew() {
        // given
        var request = new CreateUserRequest("Jan Kowalski", "jan@example.com");
        when(userRepository.existsByEmail("jan@example.com")).thenReturn(false);
        User saved = new User("Jan Kowalski", "jan@example.com");
        ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
        when(userRepository.save(any(User.class))).thenReturn(saved);

        // when
        UserResponse response = userService.createUser(request);

        // then
        assertThat(response.name()).isEqualTo("Jan Kowalski");
        assertThat(response.email()).isEqualTo("jan@example.com");
        verify(userRepository).save(any(User.class));
    }

    @Test
    void shouldThrowUserAlreadyExists_whenEmailTaken() {
        // given
        var request = new CreateUserRequest("Jan Kowalski", "jan@example.com");
        when(userRepository.existsByEmail("jan@example.com")).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> userService.createUser(request))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(USER_ALREADY_EXISTS));
    }

    // ── getUser ───────────────────────────────────────────────────────────────

    @Test
    void shouldGetUser_whenExists() {
        // given
        UUID userId = UUID.randomUUID();
        User user = new User("Jan", "jan@example.com");
        ReflectionTestUtils.setField(user, "id", userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        // when
        UserResponse response = userService.getUser(userId);

        // then
        assertThat(response.id()).isEqualTo(userId);
        assertThat(response.email()).isEqualTo("jan@example.com");
    }

    @Test
    void shouldThrowUserNotFound_whenMissing() {
        // given
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> userService.getUser(userId))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(USER_NOT_FOUND));
    }

    // ── getSpendingSummary ────────────────────────────────────────────────────

    @Test
    void shouldReturnEmptyBreakdown_whenNoCompletedTransactions() {
        // given
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(true);
        when(transactionRepository.findCompletedByUserIdInRange(
                any(), any(), any(), any())).thenReturn(List.of());

        // when
        SpendingSummaryResponse summary =
                userService.getSpendingSummary(userId, null, null, "PLN");

        // then
        assertThat(summary.totalSpent()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(summary.breakdown()).isEmpty();
        assertThat(summary.currency()).isEqualTo("PLN");
    }

    @Test
    void shouldReturnCorrectBreakdownAndPercentages_whenTransactionsExist() {
        // given
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(true);

        Transaction t1 = buildTransaction(GROCERIES, new BigDecimal("80.00"), "PLN");
        Transaction t2 = buildTransaction(DINING,    new BigDecimal("20.00"), "PLN");
        when(transactionRepository.findCompletedByUserIdInRange(
                any(), any(), any(), any())).thenReturn(List.of(t1, t2));

        // when
        SpendingSummaryResponse summary =
                userService.getSpendingSummary(userId, null, null, "PLN");

        // then
        assertThat(summary.totalSpent()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(summary.breakdown()).hasSize(2);
        // sorted descending by total — GROCERIES first
        assertThat(summary.breakdown().getFirst().category()).isEqualTo("GROCERIES");
        assertThat(summary.breakdown().getFirst().percentage())
                .isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(summary.breakdown().getLast().percentage())
                .isEqualByComparingTo(new BigDecimal("20.00"));
    }

    @Test
    void shouldThrowUserNotFound_whenUserMissingForSummary() {
        // given
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> userService.getSpendingSummary(userId, null, null, "PLN"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(USER_NOT_FOUND));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Transaction buildTransaction(Category category, BigDecimal amount, String currency) {
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 1234", currency, new BigDecimal("1000.00"));
        Transaction tx = new Transaction(card, "Merchant", amount, currency, category);
        tx.complete();
        return tx;
    }
}
