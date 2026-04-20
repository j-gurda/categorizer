package com.gurda.categorizer.service.card;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import com.gurda.categorizer.api.request.CreateCardRequest;
import com.gurda.categorizer.api.response.CardResponse;
import com.gurda.categorizer.service.instrumentation.ServiceTimer;

import lombok.RequiredArgsConstructor;

@Service
@Primary
@RequiredArgsConstructor
class InstrumentedCardService implements CardService {

    private static final String SERVICE = "CardService";

    @Qualifier("defaultCardService")
    private final CardService delegate;

    private final ServiceTimer timer;

    @Override
    public CardResponse createCard(CreateCardRequest request) {
        return timer.record(SERVICE, "createCard", () -> delegate.createCard(request));
    }

    @Override
    public CardResponse getCard(UUID cardId) {
        return timer.record(SERVICE, "getCard", () -> delegate.getCard(cardId));
    }

    @Override
    public void validateForTransaction(UUID cardId, BigDecimal amount, String currency) {
        timer.record(
                SERVICE, "validateForTransaction", () -> delegate.validateForTransaction(cardId, amount, currency));
    }
}
