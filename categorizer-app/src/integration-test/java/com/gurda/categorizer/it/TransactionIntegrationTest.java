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

    private WireMock wireMock;

    @Value("${app.http-clients.clients.OPEN_ROUTER.base-url}")
    private String wireMockBaseUrl;

    @BeforeEach
    void setUpWireMock() {
        String baseUrl = "http://" + IntegrationTestBase.WIREMOCK.getHost() + ":" + IntegrationTestBase.WIREMOCK.getFirstMappedPort();
        try {
            java.net.URL url = new java.net.URL(baseUrl + "/__admin/mappings");
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setRequestMethod("DELETE");
            conn.getResponseCode();
        } catch (Exception e) {
            // ignore cleanup errors
        }
        try {
            String json = """
                {
                    "request": {
                        "urlPattern": ".*",
                        "method": "POST"
                    },
                    "response": {
                        "status": 200,
                        "jsonBody": {
                            "choices": [{"message": {"content": "GROCERIES"}}]
                        },
                        "headers": {"Content-Type": "application/json"}
                    }
                }
                """;
            java.net.URL url = new java.net.URL(baseUrl + "/__admin/mappings");
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            conn.getOutputStream().write(json.getBytes());
            conn.getResponseCode();
        } catch (Exception e) {
            System.out.println("WireMock stub failed: " + e.getMessage());
        }
    }

    private void stubAiReturns(String category) {
        wireMock.register(post(urlEqualTo("/api/v1/chat/completions"))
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
    }

    @Nested
    @DisplayName("GET /api/v1/transactions/{transactionId}")
    class GetTransaction {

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
    }
}