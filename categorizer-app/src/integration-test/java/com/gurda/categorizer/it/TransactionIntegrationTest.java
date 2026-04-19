package com.gurda.categorizer.it;

import com.gurda.categorizer.CategorizerApplication;
import com.github.tomakehurst.wiremock.client.WireMock;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.*;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.everyItem;

/**
 * Integration tests for Transaction API (split-phase flow).
 * <p>
 * Tests the three-phase transaction flow:
 * Phase 1: Card validation (read-only TX)
 * Phase 2: Categorization (Redis cache + WireMock AI stub)
 * Phase 3: Persistence (write TX + retry)
 */
@DisplayName("Transaction Management")
class TransactionIntegrationTest extends IntegrationTestBase {

    @BeforeEach
    void setUpWireMock() {
        WIRE_MOCK_CLIENT.resetMappings();
        WIRE_MOCK_CLIENT.resetRequests();
        WIRE_MOCK_CLIENT.register(post(urlEqualTo("/api/v1/chat/completions"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                            {"choices": [{"message": {"content": "GROCERIES"}}]}
                            """)));
    }

    private void stubAiReturns(String category) {
        WIRE_MOCK_CLIENT.register(post(urlEqualTo("/api/v1/chat/completions"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                            {"choices": [{"message": {"content": "%s"}}]}
                            """.formatted(category))));
    }

    @Nested
    @DisplayName("POST /api/v1/transactions")
    class CreateTransaction {

        @Test
        @DisplayName("shouldCreateTransaction_whenHappyPath")
        void shouldCreateTransaction_whenHappyPath() {
            // given — use Alice's first card (ACTIVE, PLN, balance 650)
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";
            String requestBody = """
                {
                    "cardId": "%s",
                    "merchantName": "Biedronka",
                    "amount": 50.00,
                    "currency": "PLN"
                }
                """.formatted(cardId);
            stubAiReturns("GROCERIES");
            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(201)
                    .header("Location", notNullValue())
                    .body("id", notNullValue())
                    .body("cardId", equalTo(cardId))
                    .body("merchantName", equalTo("Biedronka"))
                    .body("amount", equalTo(50.00f))
                    .body("currency", equalTo("PLN"))
                    .body("status", equalTo("COMPLETED"))
                    .body("category", equalTo("GROCERIES"))
                    .body("metadata.categorySource", equalTo("AI"));
        }

        @Test
        @DisplayName("shouldReturn402_whenInsufficientFunds")
        void shouldReturn402_whenInsufficientFunds() {
            // given — Alice's card has balance 650, try to spend 1000
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";
            String requestBody = """
                {
                    "cardId": "%s",
                    "merchantName": "ExpensiveShop",
                    "amount": 1000.00,
                    "currency": "PLN"
                }
                """.formatted(cardId);

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(402)
                    .body("errorCode", equalTo("INSUFFICIENT_FUNDS"));
        }

        @Test
        @DisplayName("shouldReturn409_whenCardBlocked")
        void shouldReturn409_whenCardBlocked() {
            // given — Alice's second card is BLOCKED (from seed data)
            String cardId = "b1b2c3d4-0002-0002-0002-000000000002";
            String requestBody = """
                {
                    "cardId": "%s",
                    "merchantName": "AnyShop",
                    "amount": 10.00,
                    "currency": "GBP"
                }
                """.formatted(cardId);

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(409)
                    .body("errorCode", equalTo("CARD_BLOCKED"));
        }

        @Test
        @DisplayName("shouldReturn400_whenCurrencyMismatch")
        void shouldReturn400_whenCurrencyMismatch() {
            // given — Alice's card is PLN, transaction is EUR
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";
            String requestBody = """
                {
                    "cardId": "%s",
                    "merchantName": "InternationalShop",
                    "amount": 50.00,
                    "currency": "EUR"
                }
                """.formatted(cardId);

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("CURRENCY_MISMATCH"));
        }

        @Test
        @DisplayName("shouldReturn404_whenCardNotFound")
        void shouldReturn404_whenCardNotFound() {
            // given
            String cardId = "00000000-0000-0000-0000-000000000999";
            String requestBody = """
                {
                    "cardId": "%s",
                    "merchantName": "AnyShop",
                    "amount": 10.00,
                    "currency": "PLN"
                }
                """.formatted(cardId);

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(404)
                    .body("errorCode", equalTo("CARD_NOT_FOUND"));
        }

        @Test
        @DisplayName("shouldReturn400_whenInvalidAmount")
        void shouldReturn400_whenInvalidAmount() {
            // given
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";
            String requestBody = """
                {
                    "cardId": "%s",
                    "merchantName": "AnyShop",
                    "amount": -10.00,
                    "currency": "PLN"
                }
                """.formatted(cardId);

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"));
        }

        @Test
        @DisplayName("shouldUseCache_whenSameMerchant")
        void shouldUseCache_whenSameMerchant() {
            // given — use Alice's first card
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";
            String merchantName = "CachedMerchant";

            String requestBody1 = """
                {
                    "cardId": "%s",
                    "merchantName": "%s",
                    "amount": 25.00,
                    "currency": "PLN"
                }
                """.formatted(cardId, merchantName);

            String requestBody2 = """
                {
                    "cardId": "%s",
                    "merchantName": "%s",
                    "amount": 30.00,
                    "currency": "PLN"
                }
                """.formatted(cardId, merchantName);

            stubAiReturns("GROCERIES");

            // First request - should call AI
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody1)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(201)
                    .body("category", equalTo("GROCERIES"))
                    .body("metadata.categorySource", equalTo("AI"));

            // Second request - should use cache, NO WireMock call
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody2)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(201)
                    .body("category", equalTo("GROCERIES"))
                    .body("metadata.categorySource", equalTo("CACHE"));
        }

        @Test
        @DisplayName("shouldFallbackToOther_whenAiFails")
        void shouldFallbackToOther_whenAiFails() {
            // given — configure WireMock to return 500
            WIRE_MOCK_CLIENT.register(post(urlEqualTo("/api/v1/chat/completions"))
                    .willReturn(aResponse()
                            .withStatus(500)));

            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";
            String requestBody = """
                {
                    "cardId": "%s",
                    "merchantName": "FailingMerchant",
                    "amount": 15.00,
                    "currency": "PLN"
                }
                """.formatted(cardId);

            // when / then — should still succeed with fallback
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(201)
                    .body("category", equalTo("OTHER"))
                    .body("metadata.categorySource", equalTo("FALLBACK"));
        }

        @Test
        @DisplayName("shouldReturn409_whenConcurrentModification")
        void shouldReturn409_whenConcurrentModification() throws InterruptedException {
            // given — Alice's card with limited balance
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";
            String requestBodyTemplate = """
                {
                    "cardId": "%s",
                    "merchantName": "ConcurrentShop",
                    "amount": 100.00,
                    "currency": "PLN"
                }
                """.formatted(cardId);

            stubAiReturns("SHOPPING");

            // when — two parallel requests
            Thread t1 = new Thread(() -> {
                given()
                        .contentType(ContentType.JSON)
                        .body(requestBodyTemplate)
                        .when()
                        .post("/api/v1/transactions")
                        .then();
            });

            Thread t2 = new Thread(() -> {
                given()
                        .contentType(ContentType.JSON)
                        .body(requestBodyTemplate)
                        .when()
                        .post("/api/v1/transactions")
                        .then();
            });

            t1.start();
            t2.start();
            t1.join();
            t2.join();

            // then — one should succeed (201) and one should fail (409)
            var response1 = given()
                    .contentType(ContentType.JSON)
                    .body(requestBodyTemplate)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(anyOf(is(201), is(409)))
                    .extract();

            var response2 = given()
                    .contentType(ContentType.JSON)
                    .body(requestBodyTemplate)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(anyOf(is(201), is(409)))
                    .extract();

            // One should be 409 for concurrent modification
            boolean hasConflict = response1.statusCode() == 409 || response2.statusCode() == 409;
            boolean hasSuccess = response1.statusCode() == 201 || response2.statusCode() == 201;

            assertThat(hasConflict && hasSuccess, is(true));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/transactions/{transactionId}")
    class GetTransaction {

        @Test
        @DisplayName("shouldReturnTransaction_whenExists")
        void shouldReturnTransaction_whenExists() {
            // given — use a transaction from seed data
            String txId = "c1000000-0001-0001-0001-000000000001";

            // when / then
            given()
                    .when()
                    .get("/api/v1/transactions/{transactionId}", txId)
                    .then()
                    .statusCode(200)
                    .body("id", equalTo(txId))
                    .body("cardId", equalTo("b1b2c3d4-0001-0001-0001-000000000001"))
                    .body("merchantName", equalTo("Biedronka"))
                    .body("amount", equalTo(85.50f))
                    .body("currency", equalTo("PLN"))
                    .body("category", equalTo("GROCERIES"))
                    .body("status", equalTo("COMPLETED"));
        }

        @Test
        @DisplayName("shouldReturn404_whenTransactionNotFound")
        void shouldReturn404_whenTransactionNotFound() {
            // given
            String txId = UUID.randomUUID().toString();

            // when / then
            given()
                    .when()
                    .get("/api/v1/transactions/{transactionId}", txId)
                    .then()
                    .statusCode(404)
                    .body("errorCode", equalTo("TRANSACTION_NOT_FOUND"));
        }
    }

    @Nested
    @DisplayName("GET /api/v1/transactions")
    class ListTransactions {

        @Test
        @DisplayName("shouldReturn400_whenCardIdMissing")
        void shouldReturn400_whenCardIdMissing() {
            // when / then
            given()
                    .when()
                    .get("/api/v1/transactions")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"));
        }

        @Test
        @DisplayName("shouldReturn404_whenCardMissingForListing")
        void shouldReturn404_whenCardMissingForListing() {
            // given
            String cardId = "00000000-0000-0000-0000-000000000999";

            // when / then
            given()
                    .queryParam("cardId", cardId)
                    .when()
                    .get("/api/v1/transactions")
                    .then()
                    .statusCode(404)
                    .body("errorCode", equalTo("CARD_NOT_FOUND"));
        }

        @Test
        @DisplayName("shouldReturnPagedTransactions_whenFiltered")
        void shouldReturnPagedTransactions_whenFiltered() {
            // given — use Alice's first card which has 5 transactions
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";

            // when / then — filter by GROCERIES category
            given()
                    .queryParam("cardId", cardId)
                    .queryParam("category", "GROCERIES")
                    .queryParam("page", 0)
                    .queryParam("size", 10)
                    .when()
                    .get("/api/v1/transactions")
                    .then()
                    .statusCode(200)
                    .body("content", notNullValue())
                    .body("content.size()", equalTo(2))
                    .body("content.category", everyItem(equalTo("GROCERIES")))
                    .body("totalElements", equalTo(2))
                    .body("totalPages", equalTo(1));
        }

        @Test
        @DisplayName("shouldReturnPagedTransactions_withPagination")
        void shouldReturnPagedTransactions_withPagination() {
            // given — use Alice's first card which has 5 transactions
            String cardId = "b1b2c3d4-0001-0001-0001-000000000001";

            // when / then — page 0 with size 2
            given()
                    .queryParam("cardId", cardId)
                    .queryParam("page", 0)
                    .queryParam("size", 2)
                    .when()
                    .get("/api/v1/transactions")
                    .then()
                    .statusCode(200)
                    .body("content", notNullValue())
                    .body("content.size()", equalTo(2))
                    .body("totalElements", equalTo(5))
                    .body("totalPages", equalTo(3))
                    .body("number", equalTo(0))
                    .body("size", equalTo(2));
        }
    }
}