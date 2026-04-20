package com.gurda.categorizer.service.user;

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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock TransactionRepository transactionRepository;
    @Mock UserServiceObserver observer;

    @InjectMocks DefaultUserService userService;

    @Test
    void shouldCreateUserwhenEmailIsNew() {
        var request = new CreateUserRequest("Jan Kowalski", "jan@example.com");
        when(userRepository.existsByEmail("jan@example.com")).thenReturn(false);
        User saved = new User("Jan Kowalski", "jan@example.com");
        ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
        when(userRepository.save(any(User.class))).thenReturn(saved);

        UserResponse response = userService.createUser(request);

        assertThat(response.name()).isEqualTo("Jan Kowalski");
        assertThat(response.email()).isEqualTo("jan@example.com");
        verify(userRepository).save(any(User.class));
        verify(observer).onUserCreated(eq(response.id()), eq("jan@example.com"));
    }

    @Test
    void shouldThrowUserAlreadyExistswhenEmailTaken() {
        var request = new CreateUserRequest("Jan Kowalski", "jan@example.com");
        when(userRepository.existsByEmail("jan@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(request))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(USER_ALREADY_EXISTS));
        verifyNoInteractions(observer);
    }

    @Test
    void shouldGetUserwhenExists() {
        UUID userId = UUID.randomUUID();
        User user = new User("Jan", "jan@example.com");
        ReflectionTestUtils.setField(user, "id", userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        UserResponse response = userService.getUser(userId);

        assertThat(response.id()).isEqualTo(userId);
        assertThat(response.email()).isEqualTo("jan@example.com");
    }

    @Test
    void shouldThrowUserNotFoundwhenMissing() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUser(userId))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(USER_NOT_FOUND));
    }

    @Test
    void shouldReturnEmptyBreakdownwhenNoCompletedTransactions() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(true);
        when(transactionRepository.findCompletedByUserIdInRange(any(), any())).thenReturn(List.of());

        SpendingSummaryResponse summary = userService.getSpendingSummary(userId, null, null, "PLN");

        assertThat(summary.totalSpent()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(summary.breakdown()).isEmpty();
        assertThat(summary.currency()).isEqualTo("PLN");
        verify(observer).onSpendingSummaryGenerated(eq(userId), eq("PLN"), eq(BigDecimal.ZERO), eq(0));
    }

    @Test
    void shouldReturnCorrectBreakdownAndPercentageswhenTransactionsExist() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(true);

        Transaction t1 = buildTransaction(GROCERIES, new BigDecimal("80.00"), "PLN");
        Transaction t2 = buildTransaction(DINING, new BigDecimal("20.00"), "PLN");
        when(transactionRepository.findCompletedByUserIdInRange(any(), any())).thenReturn(List.of(t1, t2));

        SpendingSummaryResponse summary = userService.getSpendingSummary(userId, null, null, "PLN");

        assertThat(summary.totalSpent()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(summary.breakdown()).hasSize(2);
        assertThat(summary.breakdown().getFirst().category()).isEqualTo("GROCERIES");
        assertThat(summary.breakdown().getFirst().percentage()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(summary.breakdown().getLast().percentage()).isEqualByComparingTo(new BigDecimal("20.00"));
        verify(observer).onSpendingSummaryGenerated(eq(userId), eq("PLN"), eq(new BigDecimal("100.00")), eq(2));
    }

    @Test
    void shouldThrowUserNotFoundwhenUserMissingForSummary() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(false);

        assertThatThrownBy(() -> userService.getSpendingSummary(userId, null, null, "PLN"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(USER_NOT_FOUND));
    }

    private Transaction buildTransaction(Category category, BigDecimal amount, String currency) {
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 1234", currency, new BigDecimal("1000.00"));
        Transaction tx = new Transaction(card, "Merchant", amount, currency, category);
        tx.complete();
        return tx;
    }
}
