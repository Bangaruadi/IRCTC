package com.an.cob.ms.rail.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.HexFormat;

/**
 * Refuses to start with a missing or weak encryption key, so {cipher} values are never
 * protected by a guessable key.
 */
@Component
class EncryptionKeyValidator implements InitializingBean {

    private static final int MIN_KEY_LENGTH = 32;
    private static final int MIN_SALT_HEX_LENGTH = 16;

    private final Environment environment;

    EncryptionKeyValidator(Environment environment) {
        this.environment = environment;
    }

    private static boolean isHex(String value) {
        try {
            HexFormat.of().parseHex(value);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    @Override
    public void afterPropertiesSet() {
        String key = environment.getProperty("encrypt.key");

        if (key == null || key.length() < MIN_KEY_LENGTH) {
            throw new IllegalStateException(
                    "encrypt.key (CONFIG_SERVER_ENCRYPT_KEY) must be at least "
                            + MIN_KEY_LENGTH
                            + " characters");
        }

        String salt = environment.getProperty("encrypt.salt");

        if (salt == null
                || salt.length() < MIN_SALT_HEX_LENGTH
                || !isHex(salt)) {

            throw new IllegalStateException(
                    "encrypt.salt (CONFIG_SERVER_ENCRYPT_SALT) must be a hex string of at least "
                            + MIN_SALT_HEX_LENGTH
                            + " characters");
        }
    }
}