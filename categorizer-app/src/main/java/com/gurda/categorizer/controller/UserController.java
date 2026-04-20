package com.gurda.categorizer.controller;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.gurda.categorizer.api.request.CreateUserRequest;
import com.gurda.categorizer.api.response.SpendingSummaryResponse;
import com.gurda.categorizer.api.response.UserResponse;
import com.gurda.categorizer.service.user.UserService;

@RestController
@RequestMapping("/api/v1/users")
class UserController {

    private final UserService userService;

    UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * POST /api/v1/users
     * Creates a new user. Returns 201 with a Location header pointing to the created resource.
     * Returns 409 if the email is already registered.
     */
    @PostMapping
    ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserResponse response = userService.createUser(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    /**
     * GET /api/v1/users/{userId}/summary
     * Returns a spending summary grouped by category for all COMPLETED transactions on
     * the user's cards within the optional date range. Defaults to currency=PLN.
     *
     * @param from optional ISO-8601 UTC lower bound (inclusive)
     * @param to   optional ISO-8601 UTC upper bound (inclusive)
     */
    @GetMapping("/{userId}/summary")
    ResponseEntity<SpendingSummaryResponse> getSpendingSummary(
            @PathVariable UUID userId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "PLN") String currency) {
        return ResponseEntity.ok(userService.getSpendingSummary(userId, from, to, currency));
    }
}
