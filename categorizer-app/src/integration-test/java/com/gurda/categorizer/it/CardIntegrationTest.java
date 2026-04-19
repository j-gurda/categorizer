package com.gurda.categorizer.it;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/**
 * Integration tests for Card Management API.
 * <p>
 * Covers: POST /api/v1/cards, GET /api/v1/cards/{cardId}
 */
@DisplayName("Card Management")
class CardIntegrationTest extends IntegrationTestBase {

    @Nested
    @DisplayName("POST /api/v1/cards")
    class CreateCard {

        @Test
        @DisplayName("shouldCreateCard_whenUserExists")
        void shouldCreateCard_whenUserExists() {
            // given — use Alice's user ID from seed data
            String requestBody = """
                {
                    "userId": "a1b2c3d4-0001-0001-0001-000000000001",
                    "initialBalance": 1000.00,
                    "currency": "PLN"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/cards")
                    .then()
                    .statusCode(201)
                    .header("Location", notNullValue())
                    .body("id", notNullValue())
                    .body("userId", equalTo("a1b2c3d4-0001-0001-0001-000000000001"))
                    .body("status", equalTo("ACTIVE"))
                    .body("currency", equalTo("PLN"))
                    .body("balance", equalTo(1000.00f))
                    .body("cardNumberMasked", notNullValue())
                    .body("cardNumberMasked", startsWith("****"));
        }

        @Test
        @DisplayName("shouldReturn404_whenUserNotFoundForCard")
        void shouldReturn404_whenUserNotFoundForCard() {
            // given
            String requestBody = """
                {
                    "userId": "00000000-0000-0000-0000-000000000999",
                    "initialBalance": 500.00,
                    "currency": "USD"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/cards")
                    .then()
                    .statusCode(404)
                    .body("errorCode", equalTo("USER_NOT_FOUND"));
        }

        @Test
        @DisplayName("shouldReturn400_whenInitialBalanceNegative")
        void shouldReturn400_whenInitialBalanceNegative() {
            // given
            String requestBody = """
                {
                    "userId": "a1b2c3d4-0001-0001-0001-000000000001",
                    "initialBalance": -100.00,
                    "currency": "PLN"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/cards")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"));
        }

        @Test
        @DisplayName("shouldReturn400_whenInvalidCurrency")
        void shouldReturn400_whenInvalidCurrency() {
            // given
            String requestBody = """
                {
                    "userId": "a1b2c3d4-0001-0001-0001-000000000001",
                    "initialBalance": 100.00,
                    "currency": "INVALID"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/cards")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"));
        }

        @Test
        @DisplayName("shouldReturn400_whenCurrencyTooLong")
        void shouldReturn400_whenCurrencyTooLong() {
            // given
            String requestBody = """
                {
                    "userId": "a1b2c3d4-0001-0001-0001-000000000001",
                    "initialBalance": 100.00,
                    "currency": "PLNN"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/cards")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/cards/{cardId}")
    class GetCard {

        @Test
        @DisplayName("shouldReturnCard_whenExists")
        void shouldReturnCard_whenExists() {
            // given — use Alice's first card from seed data
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";

            // when / then
            given()
                    .when()
                    .get("/api/v1/cards/{cardId}", cardId)
                    .then()
                    .statusCode(200)
                    .body("id", equalTo(cardId))
                    .body("userId", equalTo("a1b2c3d4-0001-0001-0001-000000000001"))
                    .body("status", equalTo("ACTIVE"))
                    .body("currency", equalTo("PLN"))
                    .body("cardNumberMasked", notNullValue())
                    .body("cardNumberMasked", startsWith("****"));
        }

        @Test
        @DisplayName("shouldReturn404_whenCardNotFound")
        void shouldReturn404_whenCardNotFound() {
            // given
            String cardId = "00000000-0000-0000-0000-000000000999";

            // when / then
            given()
                    .when()
                    .get("/api/v1/cards/{cardId}", cardId)
                    .then()
                    .statusCode(404)
                    .body("errorCode", equalTo("CARD_NOT_FOUND"));
        }

        @Test
        @DisplayName("shouldReturnBlockedCard_whenCardIsBlocked")
        void shouldReturnBlockedCard_whenCardIsBlocked() {
            // given — Alice's second card is BLOCKED (from seed data)
            String cardId = "b1b2c3d4-0002-0002-0002-000000000002";

            // when / then
            given()
                    .when()
                    .get("/api/v1/cards/{cardId}", cardId)
                    .then()
                    .statusCode(200)
                    .body("id", equalTo(cardId))
                    .body("status", equalTo("BLOCKED"));
        }
    }
}