package com.gurda.categorizer.it;

import static io.restassured.config.EncoderConfig.encoderConfig;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.gurda.categorizer.CategorizerApplication;

import io.restassured.RestAssured;
import io.restassured.config.LogConfig;

/**
 * Shared base for integration tests using Testcontainers.
 * <p>
 * Starts PostgreSQL, Redis, and WireMock containers once at class load time.
 * All tests share the same containers.
 * <p>
 * Uses Spring Boot's random port for the embedded server.
 */
@SpringBootTest(classes = CategorizerApplication.class, webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
abstract class IntegrationTestBase {

    @LocalServerPort
    private int port;

    static final Network NETWORK = Network.newNetwork();

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withNetwork(NETWORK).withNetworkAliases("postgres");

    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withNetwork(NETWORK)
            .withNetworkAliases("redis")
            .withExposedPorts(6379)
            .waitingFor(Wait.forLogMessage(".*Ready to accept connections.*", 1));

    static final GenericContainer<?> WIREMOCK = new GenericContainer<>("wiremock/wiremock:3.3.1-alpine")
            .withNetwork(NETWORK)
            .withNetworkAliases("wiremock")
            .withExposedPorts(8080);

    static WireMock WIRE_MOCK_CLIENT;

    static {
        POSTGRES.start();
        REDIS.start();
        WIREMOCK.start();
        WIRE_MOCK_CLIENT = new WireMock(WIREMOCK.getHost(), WIREMOCK.getFirstMappedPort());
    }

    static void resetWireMock() {
        WIRE_MOCK_CLIENT.reset();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // Override OpenRouter base URL to point to WireMock container
        registry.add(
                "app.http-clients.clients.OPEN_ROUTER.base-url",
                () -> "http://" + WIREMOCK.getHost() + ":" + WIREMOCK.getFirstMappedPort());
        // Override Redis for merchant cache - uses custom app.redis.clients.MERCHANT_CACHE config
        registry.add("app.redis.clients.MERCHANT_CACHE.host", REDIS::getHost);
        registry.add("app.redis.clients.MERCHANT_CACHE.port", REDIS::getFirstMappedPort);
    }

    @BeforeEach
    void setUp() {
        RestAssured.port = port;
        RestAssured.config = RestAssured.config()
                .logConfig(LogConfig.logConfig().enableLoggingOfRequestAndResponseIfValidationFails())
                .encoderConfig(encoderConfig().defaultContentCharset("UTF-8"));
    }
}
