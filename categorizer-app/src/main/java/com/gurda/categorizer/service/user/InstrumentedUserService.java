package com.gurda.categorizer.service.user;

import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import com.gurda.categorizer.api.request.CreateUserRequest;
import com.gurda.categorizer.api.response.SpendingSummaryResponse;
import com.gurda.categorizer.api.response.UserResponse;
import com.gurda.categorizer.service.instrumentation.ServiceTimer;

import lombok.RequiredArgsConstructor;

@Service
@Primary
@RequiredArgsConstructor
class InstrumentedUserService implements UserService {

    private static final String SERVICE = "UserService";

    @Qualifier("defaultUserService")
    private final UserService delegate;

    private final ServiceTimer timer;

    @Override
    public UserResponse createUser(CreateUserRequest request) {
        return timer.record(SERVICE, "createUser", () -> delegate.createUser(request));
    }

    @Override
    public UserResponse getUser(UUID userId) {
        return timer.record(SERVICE, "getUser", () -> delegate.getUser(userId));
    }

    @Override
    public SpendingSummaryResponse getSpendingSummary(UUID userId, Instant from, Instant to, String currency) {
        return timer.record(
                SERVICE, "getSpendingSummary", () -> delegate.getSpendingSummary(userId, from, to, currency));
    }
}
