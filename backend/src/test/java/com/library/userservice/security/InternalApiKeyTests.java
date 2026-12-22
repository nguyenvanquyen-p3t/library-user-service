package com.library.userservice.security;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.membership.AdminMembershipPackageClient;
import java.net.http.HttpClient;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.*;

class InternalApiKeyTests extends InternalServiceTestKeys {
    private static final String ADMIN_URL = "https://admin.example.test";
    private static final InternalApiKeyProperties KEYS =
            new InternalApiKeyProperties(GATEWAY_KEY, BORROW_KEY, BOOK_KEY, ADMIN_KEY, USER_TO_ADMIN);

    @Test void requiresFourDistinctIncomingKeysAndChecksOptionalOutgoingKey() {
        for (var config : List.of(
                new InternalApiKeyProperties(null, BORROW_KEY, BOOK_KEY, ADMIN_KEY, null),
                new InternalApiKeyProperties(GATEWAY_KEY, "", BOOK_KEY, ADMIN_KEY, null),
                new InternalApiKeyProperties(GATEWAY_KEY, BORROW_KEY, " ", ADMIN_KEY, null),
                new InternalApiKeyProperties(GATEWAY_KEY, BORROW_KEY, BOOK_KEY, null, null),
                new InternalApiKeyProperties(GATEWAY_KEY, BORROW_KEY, BORROW_KEY, ADMIN_KEY, null),
                new InternalApiKeyProperties(GATEWAY_KEY, BORROW_KEY, BOOK_KEY, ADMIN_KEY, ADMIN_KEY))) {
            assertThatThrownBy(() -> new InternalApiKeyAuthenticator(config, ""))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageNotContaining(BORROW_KEY).hasMessageNotContaining(ADMIN_KEY);
        }
        assertThat(KEYS.toString()).doesNotContain(GATEWAY_KEY, BOOK_KEY, ADMIN_KEY, BORROW_KEY, USER_TO_ADMIN);
    }

    @Test void hexCaseDoesNotChangeCallerOrAllowDuplicateKeys() {
        String lower = "0a".repeat(32);
        String upper = "0A".repeat(32);
        var config = new InternalApiKeyProperties(upper, BORROW_KEY, BOOK_KEY, ADMIN_KEY, USER_TO_ADMIN);
        var authenticator = new InternalApiKeyAuthenticator(config, ADMIN_URL);
        assertThat(authenticator.authenticate(Collections.enumeration(List.of(lower)))).isEqualTo(InternalService.GATEWAY);
        var duplicate = new InternalApiKeyProperties(upper, BORROW_KEY, BOOK_KEY, ADMIN_KEY, lower);
        assertThatThrownBy(() -> new InternalApiKeyAuthenticator(duplicate, ADMIN_URL))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("USER_TO_ADMIN_KEY");
    }

    @Test void rejectsMalformedHexAndLegacyBase64() {
        for (String key : List.of("A".repeat(43) + "=", "a".repeat(63), "a".repeat(65),
                "a".repeat(63) + "g", " " + "a".repeat(63), "0x" + "a".repeat(62))) {
            var config = new InternalApiKeyProperties(key, BORROW_KEY, BOOK_KEY, ADMIN_KEY, USER_TO_ADMIN);
            assertThatThrownBy(() -> new InternalApiKeyAuthenticator(config, ADMIN_URL))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("GATEWAY_TO_USER_KEY")
                    .hasMessageNotContaining(key);
        }
    }

    @Test void aCallerOutsideAnIntrospectionAllowlistIsDenied() {
        var rule = new InternalApiAccessPolicy.Rule("POST", "/api/v1/internal/oauth2/introspect", InternalService.GATEWAY);
        assertThat(rule.permits(InternalService.BOOK)).isFalse();
    }

    @Test void outgoingKeyCannotIdentifyAnIncomingCaller() {
        var keys = new InternalApiKeyAuthenticator(KEYS, ADMIN_URL);
        assertThatThrownBy(() -> keys.authenticate(Collections.enumeration(List.of(USER_TO_ADMIN))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.INTERNAL_API_KEY_INVALID));
    }

    @Test void adminIntegrationMayBeAbsent() {
        var keys = new InternalApiKeyProperties(GATEWAY_KEY, BORROW_KEY, BOOK_KEY, ADMIN_KEY, "");
        assertThatCode(() -> new InternalApiKeyAuthenticator(keys, "")).doesNotThrowAnyException();
        assertThatThrownBy(() -> new InternalApiKeyAuthenticator(keys, ADMIN_URL)).hasMessageContaining("USER_TO_ADMIN_KEY");
        try (var http = HttpClient.newHttpClient()) {
            var client = new AdminMembershipPackageClient(new JsonMapper(), "", keys, http);
            assertThatThrownBy(() -> client.fetchVip()).isInstanceOfSatisfying(ApplicationException.class,
                    ex -> assertThat(ex.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5002", "https://a@b", "https://host/?x", "https://host/#x", "invalid url"})
    void rejectsUnsafeAdminUrl(String url) {
        try (var http = HttpClient.newHttpClient()) {
            assertThatThrownBy(() -> new AdminMembershipPackageClient(new JsonMapper(), url, KEYS, http))
                    .isInstanceOf(IllegalStateException.class).hasMessageNotContaining(url);
        }
    }
}
