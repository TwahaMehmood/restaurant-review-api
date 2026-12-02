package com.toptal.restaurants;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

abstract class IntegrationTestBase {

    private static final String TEST_JWT_SECRET = createTestSecret();

    @DynamicPropertySource
    static void configureJwtSecret(DynamicPropertyRegistry registry) {
        registry.add("security.jwt.secret-base64", () -> TEST_JWT_SECRET);
    }

    private static String createTestSecret() {
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        return Base64.getEncoder().encodeToString(secret);
    }
}
