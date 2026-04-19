package com.gurda.categorizer.it;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.*;
import static org.hamcrest.Matchers.containsString;

/**
 * Integration tests for Error Handling.
 * <p>
 * Covers: RFC 7807 Problem Detail format, requestId in MDC
 */
@DisplayName("Error Handling")
class ErrorHandlingIntegrationTest extends IntegrationTestBase {

    @Nested
    @DisplayName("Problem Detail Format")
    class ProblemDetail {

        @Test
        @DisplayName("shouldReturnProblemDetail_whenInvalidInput")
        void shouldReturnProblemDetail_whenInvalidInput() {
            // given — invalid request (missing required field)
            String requestBody = """
                {
                    "merchantName": "Test",
                    "amount": 10.00,
                    "currency": "PLN"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/transactions")
                    .then()
                    .statusCode(400)
                    .contentType(ContentType.JSON)
                    .body("type", notNullValue())
                    .body("status", equalTo(400))
                    .body("title", notNullValue())
                    .body("errorCode", equalTo("INVALID_INPUT"))
                    .body("violations", notNullValue());
        }

        @Test
        @DisplayName("shouldReturnProblemDetail_whenMalformedJson")
        void shouldReturnProblemDetail_whenMalformedJson() {
            // given — malformed JSON body
            String malformedJson = "{ invalid json }";

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(malformedJson)
                    .when()
                    .post("/api/v1/users")
                    .then()
                    .statusCode(400)
                    .contentType(ContentType.JSON)
                    .body("status", equalTo(400))
                    .body("errorCode", notNullValue());
        }

        @Test
        @DisplayName("shouldReturnProblemDetail_whenNotFound")
        void shouldReturnProblemDetail_whenNotFound() {
            // given
            String cardId = "00000000-0000-0000-0000-000000000999";

            // when / then
            given()
                    .when()
                    .get("/api/v1/cards/{cardId}", cardId)
                    .then()
                    .statusCode(404)
                    .contentType(ContentType.JSON)
                    .body("status", equalTo(404))
                    .body("errorCode", equalTo("CARD_NOT_FOUND"))
                    .body("userMessage", notNullValue());
        }

        @Test
        @DisplayName("shouldReturnProblemDetail_whenConflict")
        void shouldReturnProblemDetail_whenConflict() {
            // given — use blocked card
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
                    .contentType(ContentType.JSON)
                    .body("status", equalTo(409))
                    .body("errorCode", equalTo("CARD_BLOCKED"));
        }
    }

    @Nested
    @DisplayName("Request ID")
    class RequestId {

        @Test
        @DisplayName("shouldIncludeRequestId_whenError")
        void shouldIncludeRequestId_whenError() {
            // given — invalid request to trigger error
            String requestBody = """
                {
                    "name": "",
                    "email": "test@example.com"
                }
                """;

            // when / then — should have requestId in response
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/users")
                    .then()
                    .statusCode(400)
                    .contentType(ContentType.JSON)
                    .body("requestId", notNullValue())
                    .body("requestId", containsString("-"));
        }

        @Test
        @DisplayName("shouldIncludeRequestId_whenNotFound")
        void shouldIncludeRequestId_whenNotFound() {
            // given
            String cardId = "00000000-0000-0000-0000-000000000999";

            // when / then
            given()
                    .when()
                    .get("/api/v1/cards/{cardId}", cardId)
                    .then()
                    .statusCode(404)
                    .body("requestId", notNullValue());
        }

        @Test
        @DisplayName("shouldIncludeRequestId_whenConflict")
        void shouldIncludeRequestId_whenConflict() {
            // given — use blocked card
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
                    .body("requestId", notNullValue());
        }
    }
}