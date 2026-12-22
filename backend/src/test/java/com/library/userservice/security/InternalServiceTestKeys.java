package com.library.userservice.security;

import java.security.SecureRandom;
import java.util.HexFormat;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class InternalServiceTestKeys {
    private static final SecureRandom RANDOM = new SecureRandom();
    protected static final String KEY_HEADER = "X-Internal-Api-Key";
    protected static final String GATEWAY_KEY = randomKey();
    protected static final String BOOK_KEY = randomKey();
    protected static final String BORROW_KEY = randomKey();
    protected static final String ADMIN_KEY = randomKey();
    protected static final String USER_TO_ADMIN = randomKey();

    protected static String randomKey() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    @DynamicPropertySource
    static void internalKeys(DynamicPropertyRegistry registry) {
        registry.add("app.security.internal-api.gateway", () -> GATEWAY_KEY);
        registry.add("app.security.internal-api.book", () -> BOOK_KEY);
        registry.add("app.security.internal-api.borrow", () -> BORROW_KEY);
        registry.add("app.security.internal-api.admin", () -> ADMIN_KEY);
        registry.add("app.security.internal-api.user-to-admin", () -> USER_TO_ADMIN);
    }
}
