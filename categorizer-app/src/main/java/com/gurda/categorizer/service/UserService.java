package com.gurda.categorizer.service;

import com.gurda.categorizer.api.request.CreateUserRequest;

import static com.gurda.categorizer.api.error.ErrorCode.INVALID_INPUT;
import static com.gurda.categorizer.api.error.ErrorCode.USER_ALREADY_EXISTS;
import static com.gurda.categorizer.api.error.ErrorCode.USER_NOT_FOUND;
import com.gurda.categorizer.api.response.CategoryBreakdown;
import com.gurda.categorizer.api.response.SpendingSummaryResponse;
import com.gurda.categorizer.api.response.UserResponse;
import com.gurda.categorizer.domain.entity.Transaction;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.enums.Category;
import com.gurda.categorizer.domain.repository.TransactionRepository;
import com.gurda.categorizer.domain.repository.UserRepository;
import com.gurda.categorizer.exception.CategorizerException;
import com.gurda.categorizer.exception.UserMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final TransactionRepository transactionRepository;

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new CategorizerException(
                    USER_ALREADY_EXISTS,
                    "User already exists with email: " + request.email(),
                    new UserMessage("An account with this email address already exists.")
            );
        }
        User user = userRepository.save(new User(request.name(), request.email()));
        log.info("User created: id={}, email={}", user.getId(), user.getEmail());
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(UUID userId) {
        return userRepository.findById(userId)
                .map(this::toResponse)
                .orElseThrow(() -> new CategorizerException(
                        USER_NOT_FOUND,
                        "User not found: " + userId,
                        new UserMessage("User not found.")
                ));
    }

    /**
     * Returns a spending summary grouped by category for all COMPLETED transactions
     * on the user's cards within the optional date range and the requested currency.
     * Percentages are rounded to 2 decimal places.
     */
    @Transactional(readOnly = true)
    public SpendingSummaryResponse getSpendingSummary(
            UUID userId, Instant from, Instant to, String currency) {

        if (!userRepository.existsById(userId)) {
            throw new CategorizerException(
                    USER_NOT_FOUND,
                    "User not found for summary: " + userId,
                    new UserMessage("User not found.")
            );
        }

        if (from != null && to != null && from.isAfter(to)) {
            throw new CategorizerException(
                    INVALID_INPUT,
                    "Date range invalid: 'from' must be before 'to'",
                    new UserMessage("Invalid date range. 'from' must be before 'to'.")
            );
        }

        List<Transaction> transactions =
                transactionRepository.findCompletedByUserIdInRange(userId, currency);

        if (from != null || to != null) {
            transactions = transactions.stream()
                    .filter(t -> {
                        Instant created = t.getCreatedAt();
                        boolean afterFrom = from == null || !created.isBefore(from);
                        boolean beforeTo = to == null || !created.isAfter(to);
                        return afterFrom && beforeTo;
                    })
                    .toList();
        }

        Map<Category, BigDecimal> totals = transactions.stream()
                .collect(Collectors.groupingBy(
                        Transaction::getCategory,
                        Collectors.reducing(BigDecimal.ZERO, Transaction::getAmount, BigDecimal::add)
                ));

        BigDecimal grandTotal = totals.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<CategoryBreakdown> breakdown = totals.entrySet().stream()
                .map(e -> {
                    BigDecimal pct = grandTotal.compareTo(BigDecimal.ZERO) == 0
                            ? BigDecimal.ZERO
                            : e.getValue()
                            .divide(grandTotal, 4, RoundingMode.HALF_UP)
                            .multiply(BigDecimal.valueOf(100))
                            .setScale(2, RoundingMode.HALF_UP);
                    return new CategoryBreakdown(e.getKey().name(), e.getValue(), pct);
                })
                .sorted(Comparator.comparing(CategoryBreakdown::total).reversed())
                .toList();

        log.info("Spending summary generated: userId={}, currency={}, total={}, categories={}",
                userId, currency, grandTotal, breakdown.size());
        return new SpendingSummaryResponse(userId, currency, grandTotal, breakdown, from, to);
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getCreatedAt());
    }
}
