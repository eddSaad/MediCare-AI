package com.medicare.backend.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Stops a production start with a missing, short or publicly known secret.
 * Runs before any other bean, so before the database is opened. The message never contains a value.
 */
@Component
@Profile("prod")
public class ProdSettingsCheck implements BeanFactoryPostProcessor, EnvironmentAware {

    private static final int MIN_SECRET_BYTES = 32;
    private static final int MIN_ADMIN_PASSWORD_LENGTH = 12;
    private static final int MAX_BCRYPT_BYTES = 72;
    // Values published in this repository
    private static final Set<String> KNOWN_VALUES = Set.of(
            "dev-only-secret-change-me-please-32chars-min",
            "docker-dev-secret-change-me-32-characters",
            "change-me-with-at-least-32-characters",
            "medicare",
            "admin@medicare.ma",
            "Admin12345");

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        List<String> problems = new ArrayList<>();
        String jwtSecret = required("JWT_SECRET", "app.jwt.secret", problems);
        if (!jwtSecret.isEmpty() && jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            problems.add("JWT_SECRET is shorter than " + MIN_SECRET_BYTES + " characters");
        }
        String adminPassword = required("ADMIN_PASSWORD", "app.admin.password", problems);
        if (!adminPassword.isEmpty() && adminPassword.length() < MIN_ADMIN_PASSWORD_LENGTH) {
            problems.add("ADMIN_PASSWORD is shorter than " + MIN_ADMIN_PASSWORD_LENGTH + " characters");
        }
        if (adminPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_BYTES) {
            problems.add("ADMIN_PASSWORD is longer than " + MAX_BCRYPT_BYTES + " bytes");
        }
        required("ADMIN_EMAIL", "app.admin.email", problems);
        required("DB_PASSWORD", "spring.datasource.password", problems);
        required("CORS_ORIGINS", "app.cors.allowed-origins", problems);
        required("TRUSTED_PROXY", "server.tomcat.remoteip.internal-proxies", problems);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Production settings refused: " + String.join("; ", problems));
        }
    }

    private String required(String name, String property, List<String> problems) {
        String value = environment.getProperty(property, "").trim();
        if (value.isEmpty()) {
            problems.add(name + " is missing");
        } else if (KNOWN_VALUES.contains(value)) {
            problems.add(name + " is a known default value");
        }
        return value;
    }
}
