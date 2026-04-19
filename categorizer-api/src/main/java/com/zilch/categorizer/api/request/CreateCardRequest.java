package com.zilch.categorizer.api.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateCardRequest(

        @NotNull(message = "userId is required")
        UUID userId,

        @NotNull(message = "initialBalance is required")
        @PositiveOrZero(message = "Initial balance must be zero or positive")
        @Digits(integer = 17, fraction = 2, message = "Balance must have at most 2 decimal places")
        BigDecimal initialBalance,

        @NotBlank(message = "currency is required")
        @Pattern(regexp = "[A-Z]{3}", message = "Currency must be a 3-letter ISO 4217 code (e.g. PLN)")
        String currency
) {}
