package com.gurda.categorizer.service;

import com.gurda.categorizer.api.request.CreateCardRequest;

import static com.gurda.categorizer.api.error.ErrorCode.*;
import com.gurda.categorizer.api.response.CardResponse;
import com.gurda.categorizer.domain.entity.Card;
import com.gurda.categorizer.domain.entity.User;
import com.gurda.categorizer.domain.repository.CardRepository;
import com.gurda.categorizer.domain.repository.UserRepository;
import com.gurda.categorizer.exception.CategorizerException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CardServiceTest {

    @Mock CardRepository cardRepository;
    @Mock UserRepository userRepository;

    @InjectMocks CardService cardService;

    // ── createCard ────────────────────────────────────────────────────────────

    @Test
    void shouldCreateCard_whenUserExists() {
        // given
        UUID userId = UUID.randomUUID();
        var request = new CreateCardRequest(userId, new BigDecimal("500.00"), "PLN");
        User user = new User("Jan", "jan@example.com");
        ReflectionTestUtils.setField(user, "id", userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        Card saved = new Card(user, "**** **** **** 1234", "PLN", new BigDecimal("500.00"));
        UUID cardId = UUID.randomUUID();
        ReflectionTestUtils.setField(saved, "id", cardId);
        when(cardRepository.save(any(Card.class))).thenReturn(saved);

        // when
        CardResponse response = cardService.createCard(request);

        // then
        assertThat(response.id()).isEqualTo(cardId);
        assertThat(response.userId()).isEqualTo(userId);
        assertThat(response.currency()).isEqualTo("PLN");
        assertThat(response.balance()).isEqualByComparingTo(new BigDecimal("500.00"));
        assertThat(response.status()).isEqualTo("ACTIVE");
    }

    @Test
    void shouldThrowUserNotFound_whenUserMissingOnCardCreation() {
        // given
        UUID userId = UUID.randomUUID();
        var request = new CreateCardRequest(userId, new BigDecimal("500.00"), "PLN");
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> cardService.createCard(request))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(USER_NOT_FOUND));
    }

    // ── getCard ───────────────────────────────────────────────────────────────

    @Test
    void shouldGetCard_whenExists() {
        // given
        UUID cardId = UUID.randomUUID();
        User user = new User("Jan", "jan@example.com");
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        Card card = new Card(user, "**** **** **** 5678", "EUR", new BigDecimal("200.00"));
        ReflectionTestUtils.setField(card, "id", cardId);
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        // when
        CardResponse response = cardService.getCard(cardId);

        // then
        assertThat(response.id()).isEqualTo(cardId);
        assertThat(response.currency()).isEqualTo("EUR");
    }

    @Test
    void shouldThrowCardNotFound_whenMissing() {
        // given
        UUID cardId = UUID.randomUUID();
        when(cardRepository.findById(cardId)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> cardService.getCard(cardId))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(CARD_NOT_FOUND));
    }

    // ── validateForTransaction ────────────────────────────────────────────────

    @Test
    void shouldThrowCardBlocked_whenCardIsBlocked() {
        // given
        UUID cardId = UUID.randomUUID();
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 9999", "PLN", new BigDecimal("1000.00"));
        card.block();
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        // when / then
        assertThatThrownBy(() ->
                cardService.validateForTransaction(cardId, new BigDecimal("100.00"), "PLN"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(CARD_BLOCKED));
    }

    @Test
    void shouldThrowCurrencyMismatch_whenCurrencyDiffers() {
        // given — card is PLN, but transaction attempts EUR
        UUID cardId = UUID.randomUUID();
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 9999", "PLN", new BigDecimal("1000.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        // when / then
        assertThatThrownBy(() ->
                cardService.validateForTransaction(cardId, new BigDecimal("100.00"), "EUR"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(CURRENCY_MISMATCH));
    }

    @Test
    void shouldThrowInsufficientFunds_whenBalanceTooLow() {
        // given
        UUID cardId = UUID.randomUUID();
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 9999", "PLN", new BigDecimal("50.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        // when / then
        assertThatThrownBy(() ->
                cardService.validateForTransaction(cardId, new BigDecimal("100.00"), "PLN"))
                .isInstanceOf(CategorizerException.class)
                .satisfies(ex -> assertThat(((CategorizerException) ex).getErrorCode())
                        .isEqualTo(INSUFFICIENT_FUNDS));
    }

    @Test
    void shouldPass_whenCardIsValidAndHasSufficientFunds() {
        // given
        UUID cardId = UUID.randomUUID();
        User user = new User("Jan", "jan@example.com");
        Card card = new Card(user, "**** **** **** 1111", "PLN", new BigDecimal("500.00"));
        when(cardRepository.findById(cardId)).thenReturn(Optional.of(card));

        // when / then — no exception thrown
        cardService.validateForTransaction(cardId, new BigDecimal("100.00"), "PLN");
    }

    // ── masked PAN format ─────────────────────────────────────────────────────

    @Test
    void shouldGenerateMaskedPan_withCorrectFormat() {
        // given
        UUID userId = UUID.randomUUID();
        User user = new User("Jan", "jan@example.com");
        ReflectionTestUtils.setField(user, "id", userId);
        when(userRepository.findById(any())).thenReturn(Optional.of(user));
        when(cardRepository.save(any(Card.class))).thenAnswer(inv -> inv.getArgument(0));

        // when
        CardResponse response = cardService.createCard(
                new CreateCardRequest(userId, BigDecimal.ZERO, "PLN"));

        // then — "**** **** **** XXXX" with exactly 4 trailing digits
        assertThat(response.cardNumberMasked())
                .matches("\\*{4} \\*{4} \\*{4} \\d{4}");
    }
}
