package com.library.userservice.wallet;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.membership.AdminMembershipPackageClient;
import com.library.userservice.security.InternalApiKeyProperties;
import com.library.userservice.membership.MembershipPurchaseRepository;
import com.library.userservice.membership.MembershipPurchaseService;
import com.library.userservice.security.UserAccessTokenService;
import com.library.userservice.security.UserSecurityTestKeys;
import com.library.userservice.user.persistence.UserMembershipRepository;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter.Purpose;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import javax.net.ssl.SSLContext;
import org.springframework.test.context.bean.override.convention.TestBean;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static com.library.userservice.wallet.VnpayTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.import=", "debug=false", "app.wallet.top-up.expiration-enabled=false",
        "app.membership.purchase.expiration-enabled=false",
        "app.wallet.top-up.merchant-code=TESTCODE", "app.wallet.top-up.hash-secret=" + SECRET,
        "app.wallet.top-up.return-url=" + RETURN})
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class MembershipPurchaseIntegrationTests extends UserSecurityTestKeys {
    private static final String VIP = "/api/v1/users/me/membership/purchases";
    private static final String IPN = "/api/v1/payments/vnpay/ipn";
    private static final String PACKAGE = "VIP";
    private static final AtomicInteger ADMIN_CALLS = new AtomicInteger();
    private static final AtomicReference<String> ADMIN_PATH = new AtomicReference<>();
    private static final AtomicReference<AdminReply> ADMIN_REPLY = new AtomicReference<>();
    private static final AtomicReference<Runnable> ADMIN_BEFORE_REPLY = new AtomicReference<>();
    private static final ExecutorService ADMIN_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();
    private static HttpsServer admin;
    private static final SSLContext ADMIN_TLS = TestAdminTls.create();

    @TestBean
    HttpClient adminHttpClient;

    static HttpClient adminHttpClient() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).sslContext(ADMIN_TLS).build();
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper mapper;
    @Autowired UserAccessTokenService tokens;
    @Autowired MembershipPurchaseService service;
    @Autowired PlatformTransactionManager manager;
    @MockitoSpyBean MembershipPurchaseRepository purchases;
    @MockitoSpyBean UserMembershipRepository memberships;
    @MockitoSpyBean VnpaySandboxAdapter adapter;
    @MockitoSpyBean Clock clock;
    @LocalServerPort int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<Integer> users = new ArrayList<>();
    private Instant now;

    @DynamicPropertySource
    static void adminEndpoint(DynamicPropertyRegistry properties) throws IOException {
        if (admin == null) {
            admin = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            admin.setHttpsConfigurator(new HttpsConfigurator(ADMIN_TLS));
            admin.setExecutor(ADMIN_EXECUTOR);
            admin.createContext("/api/v1/admin/packages/", exchange -> {
                try (exchange) {
                    ADMIN_CALLS.incrementAndGet();
                    var headers = exchange.getRequestHeaders();
                    if (!"GET".equals(exchange.getRequestMethod()) || !List.of(USER_TO_ADMIN).equals(headers.get(KEY_HEADER))
                            || headers.containsKey("Authorization") || headers.containsKey("X-Admin-Access-Token")) {
                        exchange.sendResponseHeaders(401, -1);
                        return;
                    }
                    ADMIN_PATH.set(exchange.getRequestURI().getRawPath());
                    var beforeReply = ADMIN_BEFORE_REPLY.get();
                    if (beforeReply != null) beforeReply.run();
                    var reply = ADMIN_REPLY.get();
                    if (reply.status() == 302)
                        exchange.getResponseHeaders().add("Location", "/api/v1/admin/packages/redirect");
                    byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(reply.status(), body.length);
                    exchange.getResponseBody().write(body);
                }
            });
            admin.start();
        }
        properties.add("app.membership.purchase.admin-base-url", () -> "https://127.0.0.1:" + admin.getAddress().getPort());
    }

    @AfterAll
    static void stopAdmin() {
        if (admin != null) admin.stop(0);
        ADMIN_EXECUTOR.shutdownNow();
    }

    @BeforeEach
    void setup() {
        ADMIN_CALLS.set(0);
        ADMIN_PATH.set(null);
        ADMIN_BEFORE_REPLY.set(null);
        ADMIN_REPLY.set(terms(PACKAGE, "50000", 30));
        now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        doReturn(now).when(clock).instant();
    }

    @AfterEach
    void cleanup() {
        new TransactionTemplate(manager).executeWithoutResult(transaction -> {
            jdbc.execute("ALTER TABLE \"WalletTransactions\" DISABLE TRIGGER \"TR_WalletTransactions_AppendOnly\"");
            for (int id : users) {
                jdbc.update("DELETE FROM \"MembershipPurchases\" WHERE \"UserId\"=?", id);
                jdbc.update("DELETE FROM \"WalletTopUps\" WHERE \"UserId\"=?", id);
                jdbc.update("DELETE FROM \"WalletTransactions\" WHERE \"UserId\"=?", id);
                jdbc.update("DELETE FROM \"DepositHolds\" WHERE \"UserId\"=?", id);
                jdbc.update("DELETE FROM \"Users\" WHERE \"Id\"=?", id);
            }
            jdbc.execute("ALTER TABLE \"WalletTransactions\" ENABLE TRIGGER \"TR_WalletTransactions_AppendOnly\"");
        });
    }

    @Test
    void createsWithAdminTermsAndAppliesExactlyOnce() throws Exception {
        var user = user("READER", "LIBRARIAN");
        var key = UUID.randomUUID().toString();
        var created = create(user, key, PACKAGE);
        code(created, 201, "MEMBERSHIP_PURCHASE_CREATE_SUCCESS");
        var data = data(created);
        var id = id(data);
        assertThat(data.size()).isEqualTo(7);
        assertThat(data.path("price").asText()).isEqualTo("50000");
        assertThat(data.path("durationDays").asInt()).isEqualTo(30);
        assertThat(data.path("appliedAt").isNull()).isTrue();
        String url = data.at("/payment/paymentUrl").asText();
        assertThat(url).contains("vnp_TxnRef=" + Purpose.MP.reference(id), "vnp_OrderInfo=Mua+VIP+");
        assertThat(data.at("/payment/expiresAt").asText()).isEqualTo(now.plusSeconds(900).toString());

        ADMIN_REPLY.set(terms(PACKAGE, "65000", 10));
        doThrow(new ApplicationException(ErrorCode.SERVICE_UNAVAILABLE)).when(adapter).validatePaymentConfiguration();
        var replay = create(user, key, PACKAGE);
        code(replay, 200, "MEMBERSHIP_PURCHASE_CREATE_SUCCESS");
        assertThat(data(replay)).isEqualTo(data);
        code(create(user, key, "different"), 409, "IDEMPOTENCY_CONFLICT");
        assertThat(ADMIN_CALLS.get()).isEqualTo(1);

        String payment = payment(id, now, "12001");
        var before = revenue(now);
        assertThat(ipn(payment)).isEqualTo("00");
        assertThat(ipn(payment)).isEqualTo("02");
        var after = revenue(now);
        assertThat(after.path("successfulOrders").asLong()).isEqualTo(before.path("successfulOrders").asLong() + 1);
        assertThat(after.path("totalRevenue").asText()).isEqualTo(new java.math.BigInteger(
                before.path("totalRevenue").asText()).add(java.math.BigInteger.valueOf(50000)).toString());
        assertThat(expiry(user)).isEqualTo(now.plus(30, ChronoUnit.DAYS));
        assertThat(ipn(payment(id, now, "12002"))).isEqualTo("99");
        var read = get(user, id);
        code(read, 200, "MEMBERSHIP_PURCHASE_GET_SUCCESS");
        assertThat(data(read).path("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(data(read).path("appliedAt").asText()).isEqualTo(now.toString());
        assertThat(data(read).path("payment").isNull()).isTrue();
        assertThat(ADMIN_CALLS.get()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT \"AvailableBalance\" FROM \"Wallets\" WHERE \"UserId\"=?", Long.class, user.id())).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM \"WalletTransactions\" WHERE \"UserId\"=?", Long.class, user.id())).isZero();
    }

    @Test
    void rejectsUntrustedAdminCertificate() throws Exception {
        try (var untrusted = HttpClient.newHttpClient()) {
            var client = new AdminMembershipPackageClient(mapper,
                    "https://127.0.0.1:" + admin.getAddress().getPort(),
                    new InternalApiKeyProperties(
                            GATEWAY_KEY, BORROW_KEY, BOOK_KEY, ADMIN_KEY, USER_TO_ADMIN), untrusted);
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> client.fetchVip())
                    .isInstanceOfSatisfying(ApplicationException.class,
                            ex -> assertThat(ex.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
            assertThat(ADMIN_CALLS.get()).isZero();
        }
    }

    @Test
    void legacyOrdersCanStillBeReadReplayedAndPaidWithoutAdmin() throws Exception {
        var user = user("READER");
        var key = UUID.randomUUID().toString();
        var id = id(data(create(user, key, PACKAGE)));
        jdbc.update("UPDATE \"MembershipPurchases\" SET \"PackageId\"='vip-30' WHERE \"Id\"=?", id);
        var replay = create(user, key, "vip-30");
        code(replay, 200, "MEMBERSHIP_PURCHASE_CREATE_SUCCESS");
        assertThat(data(replay).path("packageId").asText()).isEqualTo("vip-30");
        assertThat(data(get(user, id))).isEqualTo(data(replay));
        code(create(user, key, PACKAGE), 409, "IDEMPOTENCY_CONFLICT");
        assertThat(ipn(payment(id, now, "12009"))).isEqualTo("00");
        assertThat(ADMIN_CALLS.get()).isEqualTo(1);
    }

    @Test
    void validatesOwnershipFieldsAndAdminReplies() throws Exception {
        var user = user("READER");
        var notReader = user("LIBRARIAN");
        var key = UUID.randomUUID().toString();
        code(create(notReader, key, PACKAGE), 403, "ACCESS_DENIED");
        code(send("POST", VIP, user, null, "{\"packageId\":\"vip-30\"}"), 400, "VALIDATION_ERROR");
        code(create(user, "not-a-uuid", PACKAGE), 400, "VALIDATION_ERROR");
        for (String body : List.of("{}", "{\"packageId\":\"  \"}", "{\"packageId\":\"vip-30\",\"amount\":10}")) {
            assertThat(send("POST", VIP, user, key, body).statusCode()).isEqualTo(400);
        }
        assertThat(ADMIN_CALLS.get()).isZero();
        for (String invalid : List.of("FREE", "vip-30", "vip", "vip/30 +")) {
            code(create(user, key, invalid), 400, "VALIDATION_ERROR");
        }
        assertThat(ADMIN_CALLS.get()).isZero();
        ADMIN_REPLY.set(new AdminReply(404,
                "{\"success\":false,\"errorCode\":\"PACKAGE_NOT_FOUND\",\"message\":\"fixture\"}"));
        code(create(user, key, PACKAGE), 404, "MEMBERSHIP_PACKAGE_NOT_FOUND");
        ADMIN_REPLY.set(terms(PACKAGE, "0", 30));
        code(create(user, key, PACKAGE), 409, "MEMBERSHIP_PACKAGE_UNAVAILABLE");
        for (var reply : List.of(terms("other", "50000", 30), terms(PACKAGE, "1", 30),
                terms(PACKAGE, "9223372036854775808", 30), terms(PACKAGE, "50000", 0),
                terms(PACKAGE, "-1", 30), terms(PACKAGE, "50000", 366),
                terms(PACKAGE, "\"50000\"", 30), terms(PACKAGE, "50000.5", 30),
                new AdminReply(200, "{\"success\":true,\"data\":{\"price\":50000,\"durationDays\":30}}"),
                new AdminReply(404, "{\"success\":false}"), new AdminReply(404, "{}"),
                new AdminReply(401, "{}"), new AdminReply(403, "{}"), new AdminReply(302, "{}"),
                new AdminReply(500, "{\"private\":\"diagnostics\"}"), new AdminReply(200, "{broken"))) {
            ADMIN_REPLY.set(reply);
            int calls = ADMIN_CALLS.get();
            code(create(user, key, PACKAGE), 503, "SERVICE_UNAVAILABLE");
            assertThat(ADMIN_CALLS.get()).isEqualTo(calls + 1);
        }
        ADMIN_REPLY.set(terms(PACKAGE, "50000", 30));
        ADMIN_BEFORE_REPLY.set(() -> {
            try { Thread.sleep(Duration.ofSeconds(4)); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
        });
        code(create(user, key, PACKAGE), 503, "SERVICE_UNAVAILABLE");
        ADMIN_BEFORE_REPLY.set(null);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM \"MembershipPurchases\" WHERE \"UserId\"=?", Long.class, user.id())).isZero();

        ADMIN_REPLY.set(terms(PACKAGE, "50000", 30));
        UUID id = id(data(create(user, key, PACKAGE)));
        assertThat(ADMIN_PATH.get()).isEqualTo("/api/v1/admin/packages/VIP");
        code(get(notReader, id), 404, "MEMBERSHIP_PURCHASE_NOT_FOUND");
        code(get(user, UUID.randomUUID()), 404, "MEMBERSHIP_PURCHASE_NOT_FOUND");
        jdbc.update("DELETE FROM \"UserRoles\" WHERE \"UserId\"=?", user.id());
        code(get(user, id), 200, "MEMBERSHIP_PURCHASE_GET_SUCCESS");
    }

    @Test
    void deletionDuringAdminLookupStopsCheckoutAndLateIpnDoesNotReactivateAccount() throws Exception {
        var user = user("READER");
        var actor = user("ADMIN");
        var oldOrder = createOrder(user);
        doReturn(now.plusSeconds(901)).when(clock).instant();
        assertThat(service.expire()).isOne();
        var patch = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port
                + "/api/v1/internal/users/" + user.id() + "/status"))
                .header(KEY_HEADER, ADMIN_KEY).header("X-Admin-Access-Token", actor.token())
                .header("Content-Type", "application/json").timeout(Duration.ofSeconds(10))
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"status\":\"DELETED\"}")).build();
        var deletion = new AtomicReference<HttpResponse<String>>();
        ADMIN_BEFORE_REPLY.set(() -> deletion.set(http.sendAsync(patch, HttpResponse.BodyHandlers.ofString()).join()));
        var checkout = create(user, UUID.randomUUID().toString(), PACKAGE);
        code(deletion.get(), 200, "USER_STATUS_UPDATE_SUCCESS");
        code(checkout, 401, "SESSION_INACTIVE");
        assertThat(ipn(payment(oldOrder, now, "12022"))).isEqualTo("00");
        assertThat(status(oldOrder)).isEqualTo("SUCCEEDED");
        assertThat(jdbc.queryForObject("SELECT \"Status\" FROM \"Users\" WHERE \"Id\"=?", String.class, user.id())).isEqualTo("DELETED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM \"MembershipPurchases\" WHERE \"UserId\"=?", Integer.class, user.id())).isOne();
    }

    @Test
    void rechecksRevokedSessionAndSerializesConcurrentCheckout() throws Exception {
        var user = user("READER");
        ADMIN_BEFORE_REPLY.set(() -> jdbc.update("UPDATE \"UserSessions\" SET \"RevokedAt\"=CURRENT_TIMESTAMP,"
                + " \"RevocationReason\"='SESSION_REVOKED' WHERE \"Id\"=?", user.sid()));
        code(create(user, UUID.randomUUID().toString(), PACKAGE), 401, "SESSION_INACTIVE");
        ADMIN_BEFORE_REPLY.set(null);
        var other = user("READER");
        var key = UUID.randomUUID().toString();
        var replies = race(() -> create(other, key, PACKAGE), () -> create(other, key, PACKAGE));
        assertThat(replies).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(200, 201);
        assertThat(id(data(replies.getFirst()))).isEqualTo(id(data(replies.getLast())));
    }

    @Test
    void serializesExtensionsAndCrossFlowPayments() throws Exception {
        var user = user("READER");
        var first = createOrder(user);
        var second = createOrder(user);
        assertThat(race(() -> ipn(payment(first, now, "12003")), () -> ipn(payment(second, now, "12004"))))
                .containsExactly("00", "00");
        assertThat(expiry(user)).isEqualTo(now.plus(60, ChronoUnit.DAYS));

        var vip = createOrder(user);
        var topUp = send("POST", "/api/v1/users/me/wallet/top-ups", user, UUID.randomUUID().toString(), "{\"amount\":\"50000\"}");
        assertThat(topUp.statusCode()).isEqualTo(201);
        var topUpId = UUID.fromString(data(topUp).path("topUpId").asText());
        var wt = signed(fields(topUpId, now, "12005", 50000));
        var mp = payment(vip, now, "12005");
        assertThat(ipn(signed(fields(topUpId, now, "12003", 50000)))).isEqualTo("99");
        assertThat(race(() -> ipn(wt), () -> ipn(mp))).containsExactlyInAnyOrder("00", "99");
        long matching = jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM "MembershipPurchases" WHERE "Id"=? AND "Status"='SUCCEEDED') +
                       (SELECT count(*) FROM "WalletTopUps" WHERE "Id"=? AND "Status"='SUCCEEDED')
                """, Long.class, vip, topUpId);
        assertThat(matching).isEqualTo(1);
        assertThat(List.of(ipn(wt), ipn(mp))).containsExactlyInAnyOrder("02", "99");
        var anotherTopUp = send("POST", "/api/v1/users/me/wallet/top-ups", user, UUID.randomUUID().toString(), "{\"amount\":\"50000\"}");
        assertThat(anotherTopUp.statusCode()).isEqualTo(201);
        var anotherTopUpId = UUID.fromString(data(anotherTopUp).path("topUpId").asText());
        assertThat(ipn(signed(fields(anotherTopUpId, now, "12014", 50000)))).isEqualTo("00");
        assertThat(ipn(payment(createOrder(user), now, "12014"))).isEqualTo("99");
    }

    @Test
    void excludesWalletTopUpsAndDepositsFromMembershipRevenue() throws Exception {
        var user = user("READER");
        var before = revenue(now);
        var topUp = send("POST", "/api/v1/users/me/wallet/top-ups", user, UUID.randomUUID().toString(), "{\"amount\":\"50000\"}");
        assertThat(topUp.statusCode()).isEqualTo(201);
        var topUpId = UUID.fromString(data(topUp).path("topUpId").asText());
        assertThat(ipn(signed(fields(topUpId, now, "12015", 50000)))).isEqualTo("00");
        var reference = UUID.randomUUID().toString();
        for (var action : List.of("hold", "deduct", "release")) {
            var body = new java.util.HashMap<String, Object>();
            body.put("userId", user.id());
            body.put("borrowReference", reference);
            body.put("operationKey", UUID.randomUUID().toString());
            if (!action.equals("release")) body.put("amount", action.equals("hold") ? "30000" : "10000");
            var result = send("POST", "/api/v1/internal/wallet/" + action, null, null, mapper.writeValueAsString(body));
            assertThat(result.statusCode()).as(result.body()).isEqualTo(200);
        }
        assertThat(revenue(now)).isEqualTo(before);
    }

    @Test
    void expiresDueOrdersAndAppliesLatePaymentForBannedUser() throws Exception {
        now = now.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).withHour(23).withMinute(45).withSecond(0).toInstant();
        doReturn(now).when(clock).instant();
        var user = user("READER");
        var id = createOrder(user);
        var due = now.plusSeconds(900);
        doReturn(due).when(clock).instant();
        assertThat(data(get(user, id)).path("status").asText()).isEqualTo("EXPIRED");
        assertThat(status(id)).isEqualTo("PENDING");
        assertThat(service.expire()).isEqualTo(1);
        var failure = fields(Purpose.MP, id, now, "12006", 50000);
        failure.put("vnp_ResponseCode", "24");
        failure.put("vnp_TransactionStatus", "02");
        assertThat(ipn(signed(failure))).isEqualTo("00");
        assertThat(status(id)).isEqualTo("EXPIRED");
        assertThat(ipn(payment(id, due, "12007"))).isEqualTo("99");
        jdbc.update("UPDATE \"Users\" SET \"Status\"='BANNED', \"MembershipTier\"='VIP', \"VipExpiredAt\"=? WHERE \"Id\"=?",
                java.sql.Timestamp.from(due.minusSeconds(1)), user.id());
        var previousDay = revenue(now);
        long orders = revenue(due).path("successfulOrders").asLong();
        assertThat(ipn(payment(id, due.minusSeconds(1), "12008"))).isEqualTo("00");
        assertThat(revenue(now)).isEqualTo(previousDay);
        assertThat(revenue(due).path("successfulOrders").asLong()).isEqualTo(orders + 1);
        assertThat(expiry(user)).isEqualTo(due.plus(30, ChronoUnit.DAYS));
        assertThat(jdbc.queryForObject("SELECT \"Status\" FROM \"Users\" WHERE \"Id\"=?", String.class, user.id())).isEqualTo("BANNED");
    }

    @Test
    void refusesToAcknowledgeCommitFailureAndKeepsOrderRetryable() throws Exception {
        var user = user("READER");
        var id = createOrder(user);
        doAnswer(invocation -> {
            invocation.callRealMethod();
            jdbc.execute("CREATE TEMP TABLE vip_commit_fixture (id integer UNIQUE DEFERRABLE INITIALLY DEFERRED) ON COMMIT DROP");
            jdbc.update("INSERT INTO vip_commit_fixture VALUES (1),(1)");
            return null;
        }).when(purchases).apply(eq(id), anyString(), any());
        String payment = payment(id, now, "12009");
        assertThat(ipn(payment)).isEqualTo("99");
        assertThat(status(id)).isEqualTo("PENDING");
        assertThat(expiry(user)).isNull();
        doCallRealMethod().when(purchases).apply(eq(id), anyString(), any());
        assertThat(ipn(payment)).isEqualTo("00");
    }

    @Test
    void expirySkipsLockedOrdersAndLimitsEachBatch() throws Exception {
        var user = user("READER");
        var locked = createOrder(user);
        var due = now.plusSeconds(900);
        doReturn(due).when(clock).instant();
        jdbc.update("""
                INSERT INTO "MembershipPurchases" ("Id", "UserId", "PackageId", "Price", "DurationDays", "PaymentSource",
                    "CreatedAt", "IdempotencyKey", "ExpiresAt", "PaymentUrl")
                SELECT gen_random_uuid(), ?, 'vip-30', 50000, 30, 'VNPAY:SANDBOX:TESTCODE',
                    ?, gen_random_uuid(), ?, 'https://example.com/payment'
                FROM generate_series(1, 101)
                """, user.id(), java.sql.Timestamp.from(now), java.sql.Timestamp.from(due));
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var lockHeld = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var locker = executor.submit(() -> new TransactionTemplate(manager).executeWithoutResult(transaction -> {
                purchases.lock(locked).orElseThrow();
                lockHeld.countDown();
                await(release);
            }));
            try {
                assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(service.expire()).isEqualTo(100);
                assertThat(status(locked)).isEqualTo("PENDING");
                assertThat(service.expire()).isEqualTo(1);
            } finally {
                release.countDown();
            }
            locker.get(10, TimeUnit.SECONDS);
        }
        assertThat(service.expire()).isEqualTo(1);
        assertThat(status(locked)).isEqualTo("EXPIRED");
    }

    @Test
    void appliesVipAfterAnAdminDowngradeAlreadyHoldingTheUserLock() throws Exception {
        var user = user("READER");
        var adminActor = user("ADMIN");
        var first = createOrder(user);
        assertThat(ipn(payment(first, now, "12012"))).isEqualTo("00");
        var second = createOrder(user);
        var adminUpdating = new CountDownLatch(1);
        var releaseAdmin = new CountDownLatch(1);
        doAnswer(invocation -> {
            adminUpdating.countDown();
            await(releaseAdmin);
            return invocation.callRealMethod();
        }).when(memberships).update(eq(user.id()), eq("FREE"), any());
        var patch = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port
                + "/api/v1/internal/users/" + user.id() + "/membership"))
                .header(KEY_HEADER, ADMIN_KEY).header("X-Admin-Access-Token", adminActor.token()).header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(20)).method("PATCH",
                        HttpRequest.BodyPublishers.ofString("{\"membershipTier\":\"FREE\",\"reason\":\"fixture\"}")).build();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var downgrade = http.sendAsync(patch, HttpResponse.BodyHandlers.ofString());
            try {
                assertThat(adminUpdating.await(5, TimeUnit.SECONDS)).isTrue();
                var callback = executor.submit(() -> ipn(payment(second, now, "12013")));
                var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                boolean blocked = false;
                while (System.nanoTime() < deadline && !blocked) {
                    blocked = Boolean.TRUE.equals(jdbc.queryForObject("""
                            SELECT EXISTS (SELECT 1 FROM pg_stat_activity
                                WHERE datname=current_database() AND wait_event_type='Lock' AND query LIKE '%"Users"%')
                            """, Boolean.class));
                    if (!blocked) Thread.sleep(20);
                }
                assertThat(blocked).isTrue();
                releaseAdmin.countDown();
                assertThat(downgrade.get(10, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
                assertThat(callback.get(10, TimeUnit.SECONDS)).isEqualTo("00");
            } finally {
                releaseAdmin.countDown();
            }
        }
        assertThat(expiry(user)).isEqualTo(now.plus(30, ChronoUnit.DAYS));
        assertThat(jdbc.queryForObject("SELECT \"MembershipTier\" FROM \"Users\" WHERE \"Id\"=?", String.class, user.id()))
                .isEqualTo("VIP");
    }

    @Test
    void verifiesBeforeDispatchAndRemovesTheOldIpnPath() throws Exception {
        var user = user("READER");
        var id = createOrder(user);
        String signed = payment(id, now, "12010");
        assertThat(ipn(signed.replace("vnp_TransactionNo=12010", "vnp_TransactionNo=12011"))).isEqualTo("97");
        assertThat(status(id)).isEqualTo("PENDING");
        var heads = send("HEAD", IPN + "?" + signed, null, null, null);
        assertThat(heads.statusCode()).isEqualTo(405);
        assertThat(heads.headers().firstValue("Allow")).contains("GET");
        assertThat(heads.body()).isEmpty();
        assertThat(send("GET", "/api/v1/payments/vnpay/top-ups/ipn?" + signed, user, null, null).statusCode()).isEqualTo(404);
        assertThat(status(id)).isEqualTo("PENDING");
    }

    private Fixture user(String... roles) {
        String name = "vip-" + UUID.randomUUID();
        int id = jdbc.queryForObject("""
                INSERT INTO "Users" ("UserName","Email","FullName") VALUES (?,?,'VIP Fixture') RETURNING "Id"
                """, Integer.class, name, name + "@example.com");
        users.add(id);
        for (String role : roles) jdbc.update("INSERT INTO \"UserRoles\" SELECT ?,\"Id\" FROM \"Roles\" WHERE \"Name\"=?", id, role);
        UUID sid = UUID.randomUUID();
        jdbc.update("INSERT INTO \"UserSessions\" (\"Id\",\"UserId\",\"ExpiresAt\") VALUES (?,?,CURRENT_TIMESTAMP+INTERVAL '30 days')", sid, id);
        return new Fixture(id, sid, tokens.issue(id, sid));
    }

    private UUID createOrder(Fixture user) throws Exception {
        var response = create(user, UUID.randomUUID().toString(), PACKAGE);
        code(response, 201, "MEMBERSHIP_PURCHASE_CREATE_SUCCESS");
        return id(data(response));
    }

    private HttpResponse<String> create(Fixture user, String key, String packageId) throws Exception {
        return send("POST", VIP, user, key, mapper.writeValueAsString(java.util.Map.of("packageId", packageId)));
    }

    private HttpResponse<String> get(Fixture user, UUID id) throws Exception {
        return send("GET", VIP + "/" + id, user, null, null);
    }

    private JsonNode revenue(Instant at) throws Exception {
        var day = at.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
        var response = send("GET", "/api/v1/internal/stats/membership-revenue?from=" + day + "&to=" + day
                + "&granularity=HOUR", null, null, null);
        code(response, 200, "MEMBERSHIP_REVENUE_STATISTICS_SUCCESS");
        return data(response);
    }

    private String ipn(String query) throws Exception {
        var response = send("GET", IPN + "?" + query, null, null, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        return mapper.readTree(response.body()).path("RspCode").asText();
    }

    private HttpResponse<String> send(String method, String path, Fixture user, String key, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(20));
        if (path.startsWith("/api/v1/internal/wallet/")) request.header(KEY_HEADER, BORROW_KEY);
        if (path.startsWith("/api/v1/internal/stats/")) request.header(KEY_HEADER, ADMIN_KEY);
        if (user != null) request.header("Authorization", "Bearer " + user.token());
        if (key != null) request.header("Idempotency-Key", key);
        if (body != null) request.header("Content-Type", "application/json");
        return http.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private void code(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(mapper.readTree(response.body()).path("messageCode").asText()).isEqualTo(code);
    }

    private JsonNode data(HttpResponse<String> response) { return mapper.readTree(response.body()).path("data"); }
    private static UUID id(JsonNode data) { return UUID.fromString(data.path("purchaseId").asText()); }
    private static String payment(UUID id, Instant paidAt, String transaction) {
        return signed(fields(Purpose.MP, id, paidAt, transaction, 50000));
    }
    private String status(UUID id) {
        return jdbc.queryForObject("SELECT \"Status\" FROM \"MembershipPurchases\" WHERE \"Id\"=?", String.class, id);
    }
    private Instant expiry(Fixture user) {
        var value = jdbc.queryForObject("SELECT \"VipExpiredAt\" FROM \"Users\" WHERE \"Id\"=?", OffsetDateTime.class, user.id());
        return value == null ? null : value.toInstant();
    }

    private static AdminReply terms(String tier, String price, int days) {
        return new AdminReply(200, """
                {"success":true,"data":{"id":2,"membershipTier":"%s","packageName":"VIP",
                 "price":%s,"durationDays":%d,"version":3}}
                """.formatted(tier, price, days));
    }

    private static <T> List<T> race(Callable<T> first, Callable<T> second) throws Exception {
        var ready = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = executor.submit(() -> { ready.await(); return first.call(); });
            var b = executor.submit(() -> { ready.await(); return second.call(); });
            ready.countDown();
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        }
    }

    private static void await(CountDownLatch gate) {
        try {
            if (!gate.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Fixture timed out");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Fixture interrupted", exception);
        }
    }

    private record AdminReply(int status, String body) {}
    private record Fixture(int id, UUID sid, String token) {}
}
