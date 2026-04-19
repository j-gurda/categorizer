package com.zilch.categorizer.controller;

import com.zilch.categorizer.api.request.CreateCardRequest;
import com.zilch.categorizer.api.response.CardResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cards")
class CardController {

    /**
     * POST /api/v1/cards
     * <p>Issues a new payment card for an existing user. The 16-digit card number is
     * generated in memory, shown once (not currently — skeleton returns 501), and only
     * its masked form ({@code **** **** **** XXXX}) is persisted.
     * Returns 201 with a Location header on success.
     */
    @PostMapping
    ResponseEntity<CardResponse> createCard(@Valid @RequestBody CreateCardRequest request) {
        // TODO: delegate to CardService
        return ResponseEntity.status(501).build();
    }

    /**
     * GET /api/v1/cards/{cardId}
     * <p>Returns card details. The full PAN is never returned; only the masked form.
     */
    @GetMapping("/{cardId}")
    ResponseEntity<CardResponse> getCard(@PathVariable UUID cardId) {
        // TODO: delegate to CardService
        return ResponseEntity.status(501).build();
    }
}
