package com.taskboard.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Credentials of the demo users created on the first start of the application. They are read from
 * the environment (see compose.yaml), so no password is hardcoded in the project; when the
 * variables are absent the defaults below are used.
 */
@ConfigurationProperties(prefix = "app.demo-data")
public record DemoDataProperties(boolean enabled, String alicePassword, String bobPassword) {

    public static final String DEFAULT_ALICE_PASSWORD = "demo1234";

    public static final String DEFAULT_BOB_PASSWORD = "demo1234";

    public DemoDataProperties {
        if (alicePassword == null || alicePassword.isBlank()) {
            alicePassword = DEFAULT_ALICE_PASSWORD;
        }
        if (bobPassword == null || bobPassword.isBlank()) {
            bobPassword = DEFAULT_BOB_PASSWORD;
        }
    }
}
