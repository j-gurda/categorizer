package com.gurda.categorizer.controller;

import com.gurda.categorizer.api.request.CreateUserRequest;
import com.gurda.categorizer.api.response.SpendingSummaryResponse;
import com.gurda.categorizer.api.response.UserResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
class UserController {

    /**
     * POST /api/v1/users
     * <p>Creates a new user. Returns 201 with a Location header pointing to the created resource.
     * Returns 409 if the email is already registered.
     */
    @PostMapping
    ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        // TODO: delegate to UserService
        return ResponseEntity.status(501).build();
    }

    /**
     * GET /api/v1/users/{userId}/summary
     * <p>Returns a spending summary grouped by category for all COMPLETED transactions on
     * the user's cards within the optional date range. Defaults to currency=PLN when not
     * specified.
     *
     * @param from optional ISO-8601 UTC lower bound (inclusive)
     * @param to   optional ISO-8601 UTC upper bound (inclusive); must be after {@code from}
     */
    @GetMapping("/{userId}/summary")
    ResponseEntity<SpendingSummaryResponse> getSpendingSummary(
            @PathVariable UUID userId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "PLN") String currency) {
        // TODO: delegate to UserService
        return ResponseEntity.status(501).build();
    }
}
