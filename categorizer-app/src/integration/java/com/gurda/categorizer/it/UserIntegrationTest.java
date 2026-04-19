package com.gurda.categorizer.it;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/**
 * Integration tests for User Management API.
 * <p>
 * Covers: POST /api/v1/users
 * <p>
 * Note: GET /api/v1/users/{id} is not implemented (per spec). Only POST /users
 * and GET /users/{id}/summary are available.
 */
@DisplayName("User Management")
class UserIntegrationTest extends IntegrationTestBase {

    @Nested
    @DisplayName("POST /api/v1/users")
    class CreateUser {

        @Test
        @DisplayName("shouldCreateUser_whenValidRequest")
        void shouldCreateUser_whenValidRequest() {
            // given
            String requestBody = """
                {
                    "name": "Test User",
                    "email": "test@example.com"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/users")
                    .then()
                    .statusCode(201)
                    .header("Location", notNullValue())
                    .body("id", notNullValue())
                    .body("name", equalTo("Test User"))
                    .body("email", equalTo("test@example.com"));
        }

        @Test
        @DisplayName("shouldReturn409_whenEmailAlreadyExists")
        void shouldReturn409_whenEmailAlreadyExists() {
            // given
            String requestBody = """
                {
                    "name": "Duplicate User",
                    "email": "alice@example.com"
                }
                """;

            // when / then — alice@example.com exists in seed data (V4__seed.sql)
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/users")
                    .then()
                    .statusCode(409)
                    .body("errorCode", equalTo("USER_ALREADY_EXISTS"))
                    .body("userMessage", notNullValue());
        }

        @Test
        @DisplayName("shouldReturn400_whenInvalidEmail")
        void shouldReturn400_whenInvalidEmail() {
            // given
            String requestBody = """
                {
                    "name": "Bad Email User",
                    "email": "not-an-email"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/users")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"))
                    .body("violations", notNullValue());
        }

        @Test
        @DisplayName("shouldReturn400_whenNameBlank")
        void shouldReturn400_whenNameBlank() {
            // given
            String requestBody = """
                {
                    "name": "",
                    "email": "valid@example.com"
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/users")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"));
        }

        @Test
        @DisplayName("shouldReturn400_whenEmailBlank")
        void shouldReturn400_whenEmailBlank() {
            // given
            String requestBody = """
                {
                    "name": "Valid Name",
                    "email": ""
                }
                """;

            // when / then
            given()
                    .contentType(ContentType.JSON)
                    .body(requestBody)
                    .when()
                    .post("/api/v1/users")
                    .then()
                    .statusCode(400)
                    .body("errorCode", equalTo("INVALID_INPUT"));
        }
    }
}