package com.an.cob.ms.rail.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Credentials for the two config-server principals. Values must come from the environment,
 * never from a committed file.
 */
@ConfigurationProperties(prefix = "app.security")
public record ConfigServerSecurityProperties(
        Principal configClient,
        Principal admin) {

    static final int MIN_PASSWORD_LENGTH = 16;

    public ConfigServerSecurityProperties {
        requireValid("app.security.config-client", configClient);
        requireValid("app.security.admin", admin);

        if (configClient.username().equals(admin.username())) {
            throw new IllegalStateException(
                    "Config client and admin must use different usernames");
        }
    }

    private static void requireValid(String prefix, Principal principal) {
        if (principal == null || isBlank(principal.username())) {
            throw new IllegalStateException(prefix + ".username must be set");
        }

        if (isBlank(principal.password())
                || looksUnresolved(principal.password())
                || principal.password().length() < MIN_PASSWORD_LENGTH) {

            throw new IllegalStateException(
                    prefix + ".password must be at least "
                            + MIN_PASSWORD_LENGTH
                            + " characters");
        }
    }

    private static boolean looksUnresolved(String value) {
        String normalized = value.trim().toLowerCase();

        return normalized.startsWith("{cipher}")
                || normalized.contains("replace_with")
                || normalized.contains("change-me")
                || normalized.contains("changeme");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public record Principal(String username, String password) {

        @Override
        public String toString() {
            return "Principal[username="
                    + username
                    + ", password=****]";
        }
    }
}