package com.gurda.categorizer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan("com.gurda.categorizer.config.properties")
public class CategorizerApplication {

    public static void main(String[] args) {
        SpringApplication.run(CategorizerApplication.class, args);
    }
}
