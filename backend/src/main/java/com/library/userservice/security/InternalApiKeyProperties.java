package com.library.userservice.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.security.internal-api")
public record InternalApiKeyProperties(String gateway, String borrow, String book, String admin, String userToAdmin) {
    @Override public String toString() { return "InternalApiKeyProperties[REDACTED]"; }
}
