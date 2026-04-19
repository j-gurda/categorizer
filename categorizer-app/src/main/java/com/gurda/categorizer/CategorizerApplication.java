package com.gurda.categorizer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.retry.annotation.EnableRetry;

/**
 * Entry point for the Smart Transaction Categorizer service.
 *
 * <p>Infrastructure auto-configuration (DataSource, JPA, Redis, Flyway) is disabled
 * here and replaced by explicit {@code @Configuration} classes under the {@code config}
 * package. This makes every infrastructure decision visible and discussable.
 *
 * <p>{@link EnableRetry} enables Spring Retry AOP proxying, used by
 * {@code TransactionPersister} to handle optimistic-lock conflicts on balance updates.
 */
@EnableRetry
@SpringBootApplication
public class CategorizerApplication {

    public static void main(String[] args) {
        SpringApplication.run(CategorizerApplication.class, args);
    }
}
