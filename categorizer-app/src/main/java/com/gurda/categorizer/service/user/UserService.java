package com.gurda.categorizer.service.user;

import java.time.Instant;
import java.util.UUID;

import com.gurda.categorizer.api.request.CreateUserRequest;
import com.gurda.categorizer.api.response.SpendingSummaryResponse;
import com.gurda.categorizer.api.response.UserResponse;

public interface UserService {
    UserResponse createUser(CreateUserRequest request);

    UserResponse getUser(UUID userId);

    SpendingSummaryResponse getSpendingSummary(UUID userId, Instant from, Instant to, String currency);
}
