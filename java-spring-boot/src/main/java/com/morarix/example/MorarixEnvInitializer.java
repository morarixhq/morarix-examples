package com.morarix.example;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Guarantees {@link MorarixEnv#load} runs before the Spring
 * {@code ApplicationContext} is refreshed — and therefore before any
 * {@code @Bean} method in {@link AppConfig} reads a {@code MORARIX_*}
 * system property — by hooking in as an
 * {@link ApplicationContextInitializer} rather than relying on
 * bean-creation ordering, which {@code @SpringBootTest} does not otherwise
 * guarantee relative to a plain JUnit 5 {@code @BeforeAll}.
 *
 * <p>{@link Application#main} doesn't need this: it calls
 * {@code MorarixEnv.load(...)} directly as the very first line, before
 * {@code SpringApplication.run(...)} even begins building a context. This
 * initializer exists so the test classes (which let
 * {@code @SpringBootTest} build the context for them) get the identical
 * ordering guarantee.
 */
public class MorarixEnvInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        MorarixEnv.load(".env.morarix");
    }
}
