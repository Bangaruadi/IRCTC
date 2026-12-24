package com.an.cob.ms.rail;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.HexFormat;

public class PasswordCreator {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final String ALPHANUMERIC =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ" +
                    "0123456789";

    private static final String ALPHANUMERIC_WITH_SPECIAL_CHARS =
            "abcdefghijklmnopqrstuvwxyz" +
                    "ABCDEFGHIJKLMNOPQRSTUVWXYZ" +
                    "0123456789" +
                    "!#^*()-_+[]{},.?~";

    public static void main(String[] args) throws IOException, InterruptedException {
        final String configServerEncryptKey = generateRandomString(64, ALPHANUMERIC);
        final String configServerEncryptSalt = generateRandomHex(32);
        final String configAdminPassword = generateRandomString(32, ALPHANUMERIC_WITH_SPECIAL_CHARS);
        final String configClientPassword = generateRandomString(32, ALPHANUMERIC_WITH_SPECIAL_CHARS);
        final String eurekaPlainPassword = generateRandomString(32, ALPHANUMERIC);
        final String jwtSecret = generateRandomString(64, ALPHANUMERIC_WITH_SPECIAL_CHARS);
        final String jwtInternalSecret = generateRandomHex(32);

        System.out.println("CONFIG_SERVER_ENCRYPT_KEY=" + configServerEncryptKey);
        System.out.println("CONFIG_SERVER_ENCRYPT_SALT=" + configServerEncryptSalt);
        System.out.println("CONFIG_ADMIN_PASSWORD=" + configAdminPassword);
        System.out.println("CONFIG_CLIENT_PASSWORD=" + configClientPassword);
        System.out.println("EUREKA_PLAIN_PASSWORD=" + eurekaPlainPassword);
        System.out.println("JWT_SECRET=" + jwtSecret);
        System.out.println("JWT_INTERNAL_SECRET=" + jwtInternalSecret);

        //setEnvironmentVariable("CONFIG_SERVER_ENCRYPT_KEY", configServerEncryptKey);
    }

    private static String generateRandomString(int length, String chars) {
        StringBuilder result = new StringBuilder(length);

        for (int i = 0; i < length; i++) {
            int index = SECURE_RANDOM.nextInt(chars.length());
            result.append(chars.charAt(index));
        }
        return result.toString();
    }

    private static String generateRandomHex(int numberOfBytes) {
        byte[] bytes = new byte[numberOfBytes];

        SECURE_RANDOM.nextBytes(bytes);

        return HexFormat.of().formatHex(bytes);
    }

    private static void setEnvironmentVariable(String name, String value) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("setx", name, value).inheritIO().start();

        int exitCode = process.waitFor();

        if (exitCode != 0) {
            throw new IllegalStateException("Failed to set environment variables: " + name);
        }

    }
}
