package com.gurda.categorizer.it;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.*;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Integration tests for Spending Summary API.
 * <p>
 * Covers: GET /api/v1/users/{userId}/summary
 */
@DisplayName("Spending Summary")
class SpendingSummaryIntegrationTest extends IntegrationTestBase {

    @Nested
    @DisplayName("GET /api/v1/users/{userId}/summary")
    class GetSpendingSummary {

        @Test
        @DisplayName("shouldReturnSpendingSummary_whenUserHasTransactions")
        void shouldReturnSpendingSummary_whenUserHasTransactions() {
            // given — Alice has transactions in seed data
            String userId = "a1b2c3d4-0001-0001-0001-000000000001";

            // when / then
            given()
                    .when()
                    .get("/api/v1/users/{userId}/summary", userId)
                    .then()
                    .statusCode(200)
                    .body("userId", equalTo(userId))
                    .body("currency", equalTo("PLN"))
                    .body("totalAmount", notNullValue())
                    .body("breakdown", notNullValue())
                    .body("breakdown.size()", greaterThan(0));
        }

        @Test
        @DisplayName("shouldReturnEmptySummary_whenNoTransactions")
        void shouldReturnEmptySummary_whenNoTransactions() {
            // given — create a new user with no transactions
            String requestBody = """
                {
                    "name": "New User No Transactions",
                    "email": "notransactions@example.com"
                }
                """;

            String userId = given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/users")
                    .then()
                    .statusCode(201)
                    .extract()
                    .path("id");

            // when / then
            given()
                    .when()
                    .get("/api/v1/users/{userId}/summary", userId)
                    .then()
                    .statusCode(200)
                    .body("userId", equalTo(userId))
                    .body("currency", equalTo("PLN"))
                    .body("totalAmount", equalTo(0.0f))
                    .body("breakdown", hasSize(0));
        }

        @Test
        @DisplayName("shouldFilterByDateRange")
        void shouldFilterByDateRange() {
            // given — use Alice's user ID
            String userId = "a1b2c3d4-0001-0001-0001-000000000001";

            // Filter to only Feb 2025 transactions
            Instant from = Instant.parse("2025-02-01T00:00:00Z");
            Instant to = Instant.parse("2025-02-28T23:59:59Z");

            // when / then
            given()
                    .queryParam("from", from.toString())
                    .queryParam("to", to.toString())
                    .when()
                    .get("/api/v1/users/{userId}/summary", userId)
                    .then()
                    .statusCode(200)
                    .body("userId", equalTo(userId))
                    .body("totalAmount", greaterThan(0.0f))
                    .body("breakdown", notNullValue());
        }

        @Test
        @DisplayName("shouldReturn400_whenFromAfterTo")
        void shouldReturn400_whenFromAfterTo() {
            // given — use Alice's user ID with inverted date range
            String userId = "a1b2c3d4-0001-0001-0001-000000000001";

            Instant from = Instant.parse("2025-12-01T00:00:00Z");
            Instant to = Instant.parse("2025-01-01T00:00:00Z");

            // when / then
            given()
                    .queryParam("from", from.toString())
                    .queryParam("to", to.toString())
                    .when()
                    .get("/api/v1/users/{userId}/summary", userId)
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"));
        }

        @Test
        @DisplayName("shouldReturn404_whenUserNotFound")
        void shouldReturn404_whenUserNotFound() {
            // given
            String userId = "00000000-0000-0000-0000-000000000999";

            // when / then
            given()
                    .when()
                    .get("/api/v1/users/{userId}/summary", userId)
                    .then()
                    .statusCode(404)
                    .body("errorCode", equalTo("USER_NOT_FOUND"));
        }

        @Test
        @DisplayName("shouldReturnSummaryWithPercentages")
        void shouldReturnSummaryWithPercentages() {
            // given — use Alice's user ID
            String userId = "a1b2c3d4-0001-0001-0001-000000000001";

            // when / then
            given()
                    .when()
                    .get("/api/v1/users/{userId}/summary", userId)
                    .then()
                    .statusCode(200)
                    .body("breakdown", notNullValue())
                    .body("breakdown.category", everyItem(notNullValue()))
                    .body("breakdown.totalAmount", everyItem(greaterThanOrEqualTo(0.0f)))
                    .body("breakdown.percentage", everyItem(greaterThanOrEqualTo(0.0f)));
        }
    }
}