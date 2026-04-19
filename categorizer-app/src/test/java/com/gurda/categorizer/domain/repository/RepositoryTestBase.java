package com.gurda.categorizer.domain.repository;

import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Shared base for all {@code @DataJpaTest} slices.
 * <p>
 * The Postgres container is started once in a static initializer and lives for
 * the full JVM run. Testcontainers registers a shutdown hook to stop it on exit.
 * <p>
 * This intentionally avoids {@code @Testcontainers} + {@code @Container}: the
 * JUnit 5 extension would stop the (static, inherited) container after each
 * test class's {@code afterAll}, which makes subsequent classes fail with
 * "Connection refused" against the cached datasource URL.
 * <p>
 * Requires Testcontainers 2.0.2+ (defaults to Docker API 1.44, compatible with
 * Docker 29.x which requires a minimum of 1.40).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
abstract class RepositoryTestBase {

    static final PostgreSQLContainer<?> POSTGRES;

    static {
        POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",      POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
