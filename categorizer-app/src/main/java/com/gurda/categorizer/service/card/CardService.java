package com.gurda.categorizer.service.card;

import com.gurda.categorizer.api.request.CreateCardRequest;
import com.gurda.categorizer.api.response.CardResponse;

import java.math.BigDecimal;
import java.util.UUID;

public interface CardService {
    CardResponse createCard(CreateCardRequest request);
    CardResponse getCard(UUID cardId);
    void validateForTransaction(UUID cardId, BigDecimal amount, String currency);
}
