package com.gurda.categorizer.controller;

import java.net.URI;
import java.util.UUID;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.gurda.categorizer.api.request.CreateCardRequest;
import com.gurda.categorizer.api.response.CardResponse;
import com.gurda.categorizer.service.card.CardService;

@RestController
@RequestMapping("/api/v1/cards")
class CardController {

    private final CardService cardService;

    CardController(CardService cardService) {
        this.cardService = cardService;
    }

    /**
     * POST /api/v1/cards
     * Issues a new payment card for an existing user. Only the masked PAN form
     * ({@code **** **** **** XXXX}) is persisted and returned; the full PAN is never stored.
     * Returns 201 with a Location header on success.
     */
    @PostMapping
    ResponseEntity<CardResponse> createCard(@Valid @RequestBody CreateCardRequest request) {
        CardResponse response = cardService.createCard(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    /**
     * GET /api/v1/cards/{cardId}
     * Returns card details. The full PAN is never returned; only the masked form.
     */
    @GetMapping("/{cardId}")
    ResponseEntity<CardResponse> getCard(@PathVariable UUID cardId) {
        return ResponseEntity.ok(cardService.getCard(cardId));
    }
}
