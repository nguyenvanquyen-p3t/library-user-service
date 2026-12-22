package com.library.userservice.internal;

import com.library.userservice.internal.service.*;
import com.library.userservice.internal.web.*;
import com.library.userservice.security.AdminActorAuthenticator;
import com.library.userservice.security.InternalService;
import com.library.userservice.security.InternalServiceTestKeys;
import com.library.userservice.wallet.service.WalletDepositService;
import com.library.userservice.wallet.web.WalletDepositController;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

import static com.library.userservice.security.InternalService.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest(classes = InternalUserHttpTests.Application.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.config.import=", "debug=false"})
@Import({IntrospectionController.class, InternalUserWalletController.class, InternalUserStatusController.class,
        InternalUserMembershipController.class, WalletDepositController.class})
@MockitoBean(types = {IntrospectionService.class, InternalUserWalletService.class, InternalUserStatusService.class,
        InternalUserMembershipService.class, WalletDepositService.class})
class InternalApiKeyHttpTests extends InternalServiceTestKeys {
    private static final String CHALLENGE = "ApiKey realm=\"libhub-internal\"";
    private static final Map<InternalService, String> KEYS = Map.of(
            ADMIN, ADMIN_KEY, BOOK, BOOK_KEY, BORROW, BORROW_KEY, GATEWAY, GATEWAY_KEY);
    private record Operation(String method, String path, Set<InternalService> allowed) {
        boolean introspect() { return path.equals("/oauth2/introspect"); }
    }
    private static final List<Operation> OPERATIONS = List.of(
            new Operation("POST", "/oauth2/introspect", Set.of(GATEWAY, BOOK, BORROW, ADMIN)),
            new Operation("GET", "/users/0", Set.of(BOOK, BORROW, ADMIN)),
            new Operation("GET", "/users/0/wallet", Set.of(BORROW, ADMIN)),
            new Operation("POST", "/wallet/hold", Set.of(BORROW)),
            new Operation("POST", "/wallet/release", Set.of(BORROW)),
            new Operation("POST", "/wallet/deduct", Set.of(BORROW)),
            new Operation("GET", "/users?size=0", Set.of(ADMIN)),
            new Operation("GET", "/stats/users", Set.of(ADMIN)),
            new Operation("GET", "/stats/membership-revenue", Set.of(ADMIN)),
            new Operation("PATCH", "/users/1/status", Set.of(ADMIN)),
            new Operation("PATCH", "/users/1/membership", Set.of(ADMIN)));

    private final HttpClient client = HttpClient.newHttpClient();
    @LocalServerPort int port;
    @Autowired JsonMapper mapper;
    @Autowired AdminActorAuthenticator actors;
    @Autowired IntrospectionService introspection;
    @Autowired WalletDepositService deposits;
    @Autowired InternalUserStatusService status;
    @Autowired InternalUserMembershipService membership;

    @AfterEach void noSideEffects() {
        verifyNoInteractions(actors, introspection, deposits, status, membership);
        client.close();
    }

    static Stream<Arguments> permissions() {
        return OPERATIONS.stream().flatMap(op -> KEYS.keySet().stream().map(service -> Arguments.of(op, service)));
    }

    // Dữ liệu cố tình sai để phân biệt request qua được lớp bảo mật với request bị chặn.
    @ParameterizedTest
    @MethodSource("permissions")
    void enforcesCallerMatrixBeforeActorAndValidation(Operation op, InternalService service) throws Exception {
        var request = request(op).header(KEY_HEADER, KEYS.get(service));
        if (!op.allowed().contains(service)) {
            check(request.header("X-Admin-Access-Token", "invalid"), 403, "ACCESS_DENIED", null);
        } else if (op.method().equals("PATCH")) {
            check(request, 401, "AUTHENTICATION_REQUIRED", "Bearer");
        } else {
            check(request, 400, op.introspect() ? "invalid_request" : null, null);
        }
    }

    static Stream<Operation> operations() { return OPERATIONS.stream(); }

    @ParameterizedTest
    @MethodSource("operations")
    void requiresOneValidHeaderEvenWithInvalidBodyOrActor(Operation op) throws Exception {
        check(request(op), 401, op.introspect() ? "invalid_client" : "AUTHENTICATION_REQUIRED", CHALLENGE);
        String key = KEYS.get(op.allowed().iterator().next());
        String code = op.introspect() ? "invalid_client" : "INTERNAL_API_KEY_INVALID";
        for (String value : List.of("", "broken", randomKey(), USER_TO_ADMIN, key + "," + key,
                "A".repeat(43) + "=", "f".repeat(63) + "g"))
            check(request(op).header(KEY_HEADER, value).header("X-Admin-Access-Token", "invalid"), 401, code, CHALLENGE);
        check(request(op).header(KEY_HEADER, key).header(KEY_HEADER, key), 401, code, CHALLENGE);
    }

    @Test void rejectsAlternativeCredentialsAndUnlistedRoutes() throws Exception {
        var op = new Operation("POST", "/wallet/hold?X-Internal-Api-Key=" + BORROW_KEY, Set.of());
        check(request(op).header("Cookie", KEY_HEADER + "=" + BORROW_KEY)
                .header("Authorization", "Bearer " + BORROW_KEY).header("X-Service-Name", "BORROW")
                .POST(HttpRequest.BodyPublishers.ofString("{\"X-Internal-Api-Key\":\"" + BORROW_KEY + "\"}")),
                401, "AUTHENTICATION_REQUIRED", CHALLENGE);
        var unknown = new Operation("GET", "/private", Set.of());
        check(request(unknown), 401, "AUTHENTICATION_REQUIRED", CHALLENGE);
        check(request(unknown).header(KEY_HEADER, "wrong"), 401, "INTERNAL_API_KEY_INVALID", CHALLENGE);
        check(request(unknown).header(KEY_HEADER, ADMIN_KEY), 403, "ACCESS_DENIED", null);
    }

    @Test void headAndOptionsDoNotRunGet() throws Exception {
        for (String method : List.of("HEAD", "OPTIONS")) {
            var response = check(request(new Operation(method, "/users", Set.of())).header(KEY_HEADER, ADMIN_KEY),
                    405, "METHOD_NOT_ALLOWED", null);
            assertThat(response.headers().firstValue("Allow")).contains("GET");
        }
    }

    private HttpRequest.Builder request(Operation op) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/internal" + op.path()))
                .header("Content-Type", op.introspect() ? "application/x-www-form-urlencoded" : "application/json")
                .method(op.method(), op.method().equals("GET") ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString("broken"));
    }

    private HttpResponse<String> check(HttpRequest.Builder request, int expected, String code, String challenge) throws Exception {
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(expected);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/json");
        assertThat(response.headers().allValues("WWW-Authenticate")).isEqualTo(challenge == null ? List.of() : List.of(challenge));
        if (response.request().method().equals("HEAD")) assertThat(response.body()).isEmpty();
        else {
            var body = mapper.readTree(response.body());
            if (body.has("error")) assertThat(response.body()).isEqualTo("{\"error\":\"" + code + "\"}");
            else {
                assertThat(body.path("success").asBoolean()).isFalse();
                if (code != null) assertThat(body.path("messageCode").asText()).isEqualTo(code);
                if (expected == 401 || expected == 403) assertThat(body.path("data").isNull()).isTrue();
            }
        }
        return response;
    }
}
