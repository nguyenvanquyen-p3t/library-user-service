package com.library.userservice.wallet;

import com.library.userservice.security.UserAccessTokenService;
import com.library.userservice.security.UserSecurityTestKeys;
import com.library.userservice.wallet.dto.DepositAmountRequest;
import com.library.userservice.wallet.dto.ReleaseDepositRequest;
import com.library.userservice.wallet.persistence.WalletTopUpRepository;
import com.library.userservice.wallet.service.WalletDepositService;
import com.library.userservice.wallet.service.WalletTopUpService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static com.library.userservice.wallet.VnpayTestSupport.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.import=", "debug=false", "app.wallet.top-up.expiration-enabled=false",
        "app.wallet.top-up.merchant-code=TESTCODE", "app.wallet.top-up.hash-secret=" + SECRET,
        "app.wallet.top-up.return-url=" + RETURN})
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class WalletTopUpIntegrationTests extends UserSecurityTestKeys {
    static final String POST = "/api/v1/users/me/wallet/top-ups";
    static final String IPN = "/api/v1/payments/vnpay/ipn";
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper mapper;
    @Autowired UserAccessTokenService tokens;
    @Autowired WalletTopUpService service;
    @Autowired WalletDepositService deposits;
    @Autowired PlatformTransactionManager manager;
    @MockitoSpyBean WalletTopUpRepository repository;
    @MockitoSpyBean Clock clock;
    @LocalServerPort int port;
    final HttpClient http = HttpClient.newHttpClient();
    final List<Integer> users = new ArrayList<>();
    Instant now;

    @BeforeEach void setup() { now = Instant.now().truncatedTo(ChronoUnit.SECONDS); doReturn(now).when(clock).instant(); }

    @AfterEach void cleanup() {
        if (users.isEmpty()) return;
        new TransactionTemplate(manager).executeWithoutResult(tx -> {
            jdbc.execute("ALTER TABLE \"WalletTransactions\" DISABLE TRIGGER \"TR_WalletTransactions_AppendOnly\"");
            for (int id : users) {
                jdbc.update("DELETE FROM \"WalletTopUps\" WHERE \"UserId\"=?", id);
                jdbc.update("DELETE FROM \"WalletTransactions\" WHERE \"UserId\"=?", id);
                jdbc.update("DELETE FROM \"DepositHolds\" WHERE \"UserId\"=?", id);
                jdbc.update("DELETE FROM \"Users\" WHERE \"Id\"=?", id);
            }
            jdbc.execute("ALTER TABLE \"WalletTransactions\" ENABLE TRIGGER \"TR_WalletTransactions_AppendOnly\"");
        });
    }

    @Test void createsReplaysReadsAndCreditsExactlyOnce() throws Exception {
        var user = user(true); String key = UUID.randomUUID().toString();
        var created = create(user, key, "50000"); code(created, 201, "WALLET_TOP_UP_CREATE_SUCCESS");
        var data = data(created); UUID id = UUID.fromString(data.path("topUpId").asText());
        assertThat(data.size()).isEqualTo(4); assertThat(data.path("payment").size()).isEqualTo(3);
        assertThat(data.at("/payment/paymentUrl").asText()).startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?");
        assertThat(data.at("/payment/expiresAt").asText()).isEqualTo(now.plusSeconds(900).toString());
        code(create(user, key, "50000"), 200, "WALLET_TOP_UP_CREATE_SUCCESS");
        assertThat(data(create(user, key, "50000"))).isEqualTo(data);
        code(create(user, key, "50001"), 409, "IDEMPOTENCY_CONFLICT");
        assertBalances(user, 0, 0, 0);
        var read = get(user, id); code(read, 200, "WALLET_TOP_UP_GET_SUCCESS");
        assertThat(data(read).path("creditedAt").isNull()).isTrue();
        var snapshot = jdbc.queryForMap("SELECT * FROM \"WalletTopUps\" WHERE \"Id\"=?", id);
        get(user, id); assertThat(jdbc.queryForMap("SELECT * FROM \"WalletTopUps\" WHERE \"Id\"=?", id)).isEqualTo(snapshot);
        String query = signed(fields(id, now, "123", 50000));
        ipn(query, "00"); ipn(query, "02"); assertBalances(user, 50000, 0, 1);
        assertThat(data(get(user, id)).path("payment").isNull()).isTrue();
        assertThat(data(get(user, id)).path("creditedAt").asText()).isEqualTo(now.toString());
        assertThat(data(create(user, key, "50000")).path("status").asText()).isEqualTo("SUCCEEDED");
        ipn(signed(fields(id, now, "124", 50000)), "99"); assertBalances(user, 50000, 0, 1);
    }

    @Test void validatesBodyKeyOwnershipAndWalletWithoutLeakingOtherRequests() throws Exception {
        var user = user(true); var other = user(true); var noWallet = user(false);
        for (String body : List.of("{}", "{\"amount\":50000}", "{\"amount\":\"050000\"}", "{\"amount\":\"0\"}",
                "{\"amount\":\"9223372036854775808\"}", "{\"amount\":\"50000\",\"userId\":1}"))
            code(send("POST", POST, body, user.token(), "key", UUID.randomUUID().toString()), 400, "VALIDATION_ERROR");
        for (String amount : List.of("4999", "5000001")) code(create(user, UUID.randomUUID().toString(), amount), 400, "VALIDATION_ERROR");
        code(send("POST", POST, "{\"amount\":\"50000\"}", user.token(), null, null), 400, "VALIDATION_ERROR");
        code(create(user, "invalid-key", "50000"), 400, "VALIDATION_ERROR");
        code(send("POST", POST, "{\"amount\":\"50000\"}", user.token(), "duplicate", UUID.randomUUID().toString()), 400, "VALIDATION_ERROR");
        code(send("POST", POST, "{", user.token(), "key", UUID.randomUUID().toString()), 400, "INVALID_REQUEST");
        code(send("POST", POST, "{}", null, null, null), 401, "AUTHENTICATION_REQUIRED");
        UUID id = created(user); code(get(other, id), 404, "WALLET_TOP_UP_NOT_FOUND");
        code(get(other, UUID.randomUUID()), 404, "WALLET_TOP_UP_NOT_FOUND");
        code(create(noWallet, UUID.randomUUID().toString(), "50000"), 403, "ACCESS_DENIED");
        code(get(noWallet, id), 403, "ACCESS_DENIED");
        code(send("GET", POST + "/bad-uuid", null, user.token(), null, null), 400, "VALIDATION_ERROR");
        code(send("GET", "/api/v1/payments/other", null, null, null, null), 401, "AUTHENTICATION_REQUIRED");
        assertBalances(user, 0, 0, 0);
    }

    @ParameterizedTest @CsvSource({"BANNED", "DELETED"})
    void expiredReadsDoNotWriteAndLateSuccessCanCreditInactiveUsers(String status) throws Exception {
        var user = user(true); UUID id = created(user);
        doReturn(now.plusSeconds(901)).when(clock).instant();
        assertThat(data(get(user, id)).path("status").asText()).isEqualTo("EXPIRED");
        assertThat(status(id)).isEqualTo("PENDING"); assertThat(service.expire()).isEqualTo(1);
        jdbc.update("UPDATE \"Users\" SET \"Status\"=? WHERE \"Id\"=?", status, user.id());
        jdbc.update("UPDATE \"UserSessions\" SET \"RevokedAt\"=CURRENT_TIMESTAMP,\"RevocationReason\"=? WHERE \"Id\"=?",
                "ACCOUNT_" + status, user.sid());
        ipn(signed(fields(id, now.plusSeconds(899), "123", 50000)), "00");
        assertThat(status(id)).isEqualTo("SUCCEEDED"); assertBalances(user, 50000, 0, 1);
        code(get(user, id), 401, "SESSION_INACTIVE");
        assertThat(jdbc.queryForObject("SELECT \"Status\" FROM \"Users\" WHERE \"Id\"=?", String.class, user.id())).isEqualTo(status);
    }

    @ParameterizedTest @CsvSource({"24,CANCELLED", "11,EXPIRED", "51,FAILED"})
    void processesNegativeOutcomesAndAllowsLaterValidSuccess(String response, String expected) throws Exception {
        var user = user(true); UUID id = created(user);
        var fields = fields(id, now, "123", 50000); fields.put("vnp_ResponseCode", response); fields.put("vnp_TransactionStatus", "02");
        ipn(signed(fields), "00"); ipn(signed(fields), "00");
        assertThat(status(id)).isEqualTo(expected); assertBalances(user, 0, 0, 0);
        ipn(signed(fields(id, now, "123", 50000)), "00"); assertBalances(user, 50000, 0, 1);
        ipn(signed(fields), "99"); assertThat(status(id)).isEqualTo("SUCCEEDED");
    }

    @Test void acknowledgesLateFailureAfterExpiryWithoutChangingState() throws Exception {
        var user = user(true); UUID id = created(user); doReturn(now.plusSeconds(900)).when(clock).instant();
        service.expire();
        var fields = fields(id, now, "0", 50000); fields.put("vnp_ResponseCode", "24"); fields.put("vnp_TransactionStatus", "02");
        fields.remove("vnp_PayDate"); ipn(signed(fields), "00");
        assertThat(status(id)).isEqualTo("EXPIRED"); assertBalances(user, 0, 0, 0);
    }

    @Test void rejectsOutOfWindowFutureMissingEvidenceAndConflictsWithoutWriting() throws Exception {
        var user = user(true); UUID id = created(user);
        doReturn(now.plusSeconds(1000)).when(clock).instant();
        for (Instant paid : List.of(now.minusSeconds(1), now.plusSeconds(900), now.plusSeconds(1001)))
            ipn(signed(fields(id, paid, "123", 50000)), "99");
        var fields = fields(id, now, "123", 50000); fields.remove("vnp_PayDate"); ipn(signed(fields), "99");
        fields = fields(id, now, "123", 50000); fields.put("vnp_ResponseCode", "00"); fields.put("vnp_TransactionStatus", "02"); ipn(signed(fields), "99");
        ipn(signed(fields(UUID.randomUUID(), now, "123", 50000)), "01");
        ipn(signed(fields(id, now, "123", 50001)), "04");
        String query = signed(fields(id, now, "123", 50000)); ipn(query + "&vnp_Amount=5000000", "99");
        ipn(query.replace("5000000", "5100000"), "97");
        assertThat(status(id)).isEqualTo("PENDING"); assertBalances(user, 0, 0, 0);
    }

    @Test void refusesOverflowWithoutPartialCredit() throws Exception {
        var user = user(true); UUID id = created(user);
        jdbc.update("UPDATE \"Wallets\" SET \"AvailableBalance\"=? WHERE \"UserId\"=?", Long.MAX_VALUE, user.id());
        ipn(signed(fields(id, now, "123", 50000)), "99");
        assertBalances(user, Long.MAX_VALUE, 0, 0); assertThat(status(id)).isEqualTo("PENDING");
    }

    @Test void rejectsNonGetIncludingHeadBeforeAnyPaymentProcessing() throws Exception {
        var user = user(true); UUID id = created(user); String path = IPN + "?" + signed(fields(id, now, "123", 50000));
        for (String method : List.of("HEAD", "POST", "PUT", "OPTIONS")) {
            var result = send(method, path, null, "invalid", null, null);
            assertThat(result.statusCode()).isEqualTo(405); assertThat(result.headers().firstValue("Allow")).contains("GET");
            if ("HEAD".equals(method)) assertThat(result.body()).isEmpty();
            else assertThat(mapper.readTree(result.body()).path("RspCode").asText()).isEqualTo("99");
        }
        assertThat(status(id)).isEqualTo("PENDING");
        var result = send("GET", IPN, "vnp_SecureHash=ignored", null, null, null);
        assertThat(mapper.readTree(result.body()).path("RspCode").asText()).isEqualTo("97");
    }

    @Test void rollsBackCreditWriteAndDeferredCommitErrorsAndAllowsRetry() throws Exception {
        var user = user(true); UUID id = created(user); String query = signed(fields(id, now, "123", 50000));
        for (boolean commit : List.of(false, true)) {
            doAnswer(call -> {
                call.callRealMethod();
                if (!commit) throw new DataAccessResourceFailureException("private-topup-fixture");
                failAtCommit(); return null;
            }).when(repository).credit(any(), anyString(), any());
            ipn(query, "99"); assertBalances(user, 0, 0, 0); assertThat(status(id)).isEqualTo("PENDING"); reset(repository);
        }
        ipn(query, "00"); assertBalances(user, 50000, 0, 1);
    }

    @Test void rollsBackRequestInsertionIncludingCommitAndKeepsKeyReusable() throws Exception {
        var user = user(true); String key = UUID.randomUUID().toString();
        for (boolean commit : List.of(false, true)) {
            doAnswer(call -> {
                var result = call.callRealMethod();
                if (!commit) throw new DataAccessResourceFailureException("private-topup-fixture");
                failAtCommit(); return result;
            }).when(repository).insert(any(), eq(user.id()), anyLong(), any(), anyString(), any(), any(), anyString());
            var response = create(user, key, "50000");
            code(response, commit ? 500 : 503, commit ? "INTERNAL_ERROR" : "SERVICE_UNAVAILABLE");
            assertThat(count(user, "WalletTopUps")).isZero(); reset(repository);
        }
        code(create(user, key, "50000"), 201, "WALLET_TOP_UP_CREATE_SUCCESS");
    }

    @Test void concurrentPostUsesOneRequestAndKeysAreScopedToUser() throws Exception {
        var user = user(true); String key = UUID.randomUUID().toString();
        var results = together(() -> create(user, key, "50000"), () -> create(user, key, "50000"));
        assertThat(results.stream().map(HttpResponse::statusCode)).containsExactlyInAnyOrder(200, 201);
        assertThat(data(results.get(0))).isEqualTo(data(results.get(1))); assertThat(count(user, "WalletTopUps")).isEqualTo(1);
        var other = user(true); code(create(other, key, "50000"), 201, "WALLET_TOP_UP_CREATE_SUCCESS");
    }

    @Test void concurrentIdenticalIpnsCreditOnlyOnce() throws Exception {
        var user = user(true); UUID id = created(user); String query = signed(fields(id, now, "123", 50000));
        var results = together(() -> ipnResult(query), () -> ipnResult(query));
        assertThat(List.of(ipnCode(results.get(0)), ipnCode(results.get(1)))).containsExactlyInAnyOrder("00", "02");
        assertBalances(user, 50000, 0, 1);
    }

    @Test void competingPaymentsForOneRequestAndOnePaymentForTwoRequestsDoNotDoubleCredit() throws Exception {
        var user = user(true); UUID first = created(user), second = created(user);
        var results = together(() -> ipnResult(signed(fields(first, now, "123", 50000))),
                () -> ipnResult(signed(fields(first, now, "124", 50000))));
        assertThat(List.of(ipnCode(results.get(0)), ipnCode(results.get(1)))).containsExactlyInAnyOrder("00", "99");
        String used = jdbc.queryForObject("SELECT \"PaymentTransactionId\" FROM \"WalletTopUps\" WHERE \"Id\"=?", String.class, first);
        ipn(signed(fields(second, now, used, 50000)), "99"); assertBalances(user, 50000, 0, 1);
        UUID third = created(user), fourth = created(user);
        results = together(() -> ipnResult(signed(fields(third, now, "125", 50000))),
                () -> ipnResult(signed(fields(fourth, now, "125", 50000))));
        assertThat(List.of(ipnCode(results.get(0)), ipnCode(results.get(1)))).containsExactlyInAnyOrder("00", "99");
        assertBalances(user, 100000, 0, 2);
    }

    @Test void topUpSerializesWithHoldAndReleaseOnTheSameWallet() throws Exception {
        var user = user(true); UUID first = created(user);
        jdbc.update("UPDATE \"Wallets\" SET \"AvailableBalance\"=100000 WHERE \"UserId\"=?", user.id());
        String reference = UUID.randomUUID().toString();
        together(() -> ipnResult(signed(fields(first, now, "123", 50000))), () -> {
            deposits.hold(new DepositAmountRequest(user.id(), reference, UUID.randomUUID().toString(), "25000")); return null;
        });
        assertBalances(user, 125000, 25000, 2);
        UUID second = created(user);
        together(() -> ipnResult(signed(fields(second, now, "124", 50000))), () -> {
            deposits.release(new ReleaseDepositRequest(user.id(), reference, UUID.randomUUID().toString())); return null;
        });
        assertBalances(user, 200000, 0, 4);
    }

    @Test void postRechecksSessionAfterWaitingForUserLock() throws Exception {
        var user = user(true);
        withLock("Users", user.id(), () -> create(user, UUID.randomUUID().toString(), "50000"), () -> {
            jdbc.update("UPDATE \"UserSessions\" SET \"RevokedAt\"=CURRENT_TIMESTAMP,\"RevocationReason\"='LOGOUT' WHERE \"Id\"=?", user.sid());
        }, result -> code(result, 401, "SESSION_INACTIVE"));
        assertThat(count(user, "WalletTopUps")).isZero();
    }

    @Test void expirationSkipsIpnLockedRequestsAndLateIpnWinsAfterExpiryCommit() throws Exception {
        var user = user(true); UUID id = created(user); doReturn(now.plusSeconds(901)).when(clock).instant();
        withLock("WalletTopUps", id, () -> ipnResult(signed(fields(id, now.plusSeconds(60), "123", 50000))),
                () -> assertThat(java.util.concurrent.CompletableFuture.supplyAsync(service::expire).join()).isEqualTo(0),
                result -> assertThat(ipnCode(result)).isEqualTo("00"));
        assertThat(status(id)).isEqualTo("SUCCEEDED"); assertBalances(user, 50000, 0, 1);
        UUID second = created(user); doReturn(now.plusSeconds(1802)).when(clock).instant();
        assertThat(service.expire()).isEqualTo(1);
        ipn(signed(fields(second, now.plusSeconds(960), "124", 50000)), "00"); assertBalances(user, 100000, 0, 2);
    }

    @Test void expiryLimitsBatchesAndRollsBackFailedUpdates() throws Exception {
        var user = user(true);
        for (int i = 0; i < 101; i++) repository.insert(UUID.randomUUID(), user.id(), 50000, UUID.randomUUID(), "VNPAY:SANDBOX:TESTCODE",
                now.minusSeconds(1000), now.minusSeconds(100), "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?fixture=placeholder");
        doAnswer(call -> { call.callRealMethod(); throw new DataAccessResourceFailureException("private-topup-fixture"); }).when(repository).expire(any());
        assertThatThrownBy(() -> service.expire()).isInstanceOf(DataAccessResourceFailureException.class); reset(repository);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM \"WalletTopUps\" WHERE \"UserId\"=? AND \"Status\"='PENDING'", Long.class, user.id())).isEqualTo(101);
        assertThat(service.expire()).isEqualTo(100); assertThat(service.expire()).isEqualTo(1); assertThat(service.expire()).isZero();
    }

    void failAtCommit() {
        jdbc.execute("CREATE TEMP TABLE topup_commit_fixture (id integer UNIQUE DEFERRABLE INITIALLY DEFERRED) ON COMMIT DROP");
        jdbc.update("INSERT INTO topup_commit_fixture VALUES (1),(1)");
    }
    Fixture user(boolean reader) {
        String name = "topup-" + UUID.randomUUID();
        int id = jdbc.queryForObject("INSERT INTO \"Users\" (\"UserName\",\"Email\",\"FullName\") VALUES (?,?,'Topup Fixture') RETURNING \"Id\"", Integer.class, name, name + "@example.com");
        users.add(id); if (reader) jdbc.update("INSERT INTO \"UserRoles\" SELECT ?,\"Id\" FROM \"Roles\" WHERE \"Name\"='READER'", id);
        UUID sid = UUID.randomUUID(); jdbc.update("INSERT INTO \"UserSessions\" (\"Id\",\"UserId\",\"ExpiresAt\") VALUES (?,?,CURRENT_TIMESTAMP+INTERVAL '30 days')", sid, id);
        return new Fixture(id, sid, tokens.issue(id, sid));
    }
    UUID created(Fixture user) throws Exception {
        var response = create(user, UUID.randomUUID().toString(), "50000"); code(response, 201, "WALLET_TOP_UP_CREATE_SUCCESS");
        return UUID.fromString(data(response).path("topUpId").asText());
    }
    HttpResponse<String> create(Fixture user, String key, String amount) throws Exception {
        return send("POST", POST, "{\"amount\":\"" + amount + "\"}", user.token(), "key", key);
    }
    HttpResponse<String> get(Fixture user, UUID id) throws Exception { return send("GET", POST + "/" + id, null, user.token(), null, null); }
    HttpResponse<String> ipnResult(String query) throws Exception { return send("GET", IPN + "?" + query, null, "invalid", null, null); }
    void ipn(String query, String expected) throws Exception { assertThat(ipnCode(ipnResult(query))).isEqualTo(expected); }
    String ipnCode(HttpResponse<String> result) throws Exception {
        assertThat(result.statusCode()).isEqualTo(200); assertThat(result.headers().firstValue("Cache-Control")).contains("no-store");
        var node = mapper.readTree(result.body()); assertThat(node.size()).isEqualTo(2);
        assertThat(node.has("Message")).isTrue(); assertThat(result.body()).doesNotContain(SECRET, "private-topup-fixture");
        return node.path("RspCode").asText();
    }
    HttpResponse<String> send(String method, String path, String body, String token, String keyMode, String key) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(20));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (keyMode != null) { builder.header("Idempotency-Key", key); if ("duplicate".equals(keyMode)) builder.header("Idempotency-Key", key); }
        if (body != null) builder.header("Content-Type", "application/json");
        return http.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
    void code(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(mapper.readTree(response.body()).path("messageCode").asText()).isEqualTo(code);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(response.body()).doesNotContain(SECRET, "private-topup-fixture");
    }
    JsonNode data(HttpResponse<String> response) throws Exception { return mapper.readTree(response.body()).path("data"); }
    String status(UUID id) { return jdbc.queryForObject("SELECT \"Status\" FROM \"WalletTopUps\" WHERE \"Id\"=?", String.class, id); }
    long count(Fixture user, String table) { return jdbc.queryForObject("SELECT count(*) FROM \"" + table + "\" WHERE \"UserId\"=?", Long.class, user.id()); }
    void assertBalances(Fixture user, long available, long held, long ledger) {
        assertThat(jdbc.queryForObject("SELECT \"AvailableBalance\" FROM \"Wallets\" WHERE \"UserId\"=?", Long.class, user.id())).isEqualTo(available);
        assertThat(jdbc.queryForObject("SELECT \"HeldBalance\" FROM \"Wallets\" WHERE \"UserId\"=?", Long.class, user.id())).isEqualTo(held);
        assertThat(jdbc.queryForObject("SELECT coalesce(sum(\"RemainingAmount\"),0)::bigint FROM \"DepositHolds\" WHERE \"UserId\"=?", Long.class, user.id())).isEqualTo(held);
        assertThat(count(user, "WalletTransactions")).isEqualTo(ledger);
    }
    <T> List<T> together(Callable<T> first, Callable<T> second) throws Exception {
        var gate = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = executor.submit(() -> { await(gate); return first.call(); });
            var b = executor.submit(() -> { await(gate); return second.call(); }); gate.countDown();
            // ArrayList chấp nhận null cho thao tác cọc không có HTTP response.
            var results = new ArrayList<T>(); results.add(a.get(20, TimeUnit.SECONDS)); results.add(b.get(20, TimeUnit.SECONDS)); return results;
        }
    }
    void withLock(String table, Object id, Callable<HttpResponse<String>> action, Runnable beforeCommit, CheckedResponse check) throws Exception {
        var locked = new CountDownLatch(1); var release = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var blocker = executor.submit(() -> new TransactionTemplate(manager).execute(tx -> {
                jdbc.queryForObject("SELECT \"Id\" FROM \"" + table + "\" WHERE \"Id\"=? FOR UPDATE", Object.class, id);
                locked.countDown(); await(release); beforeCommit.run(); return null;
            }));
            try {
                assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue(); var pending = executor.submit(action);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8); boolean waiting = false;
                while (System.nanoTime() < deadline) {
                    waiting = Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM pg_stat_activity WHERE datname=current_database() AND pid<>pg_backend_pid() AND wait_event_type='Lock' AND query LIKE ?)", Boolean.class, "%" + table + "%"));
                    if (waiting) break; Thread.sleep(20);
                }
                assertThat(waiting).as("Chờ khóa PostgreSQL thật: " + table).isTrue();
                release.countDown(); check.accept(pending.get(20, TimeUnit.SECONDS)); blocker.get(20, TimeUnit.SECONDS);
            } finally { release.countDown(); }
        }
    }
    static void await(CountDownLatch latch) {
        try { if (!latch.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("fixture-timeout"); }
        catch (InterruptedException exception) { Thread.currentThread().interrupt(); throw new IllegalStateException("fixture-interrupted"); }
    }
    interface CheckedResponse { void accept(HttpResponse<String> response) throws Exception; }
    record Fixture(int id, UUID sid, String token) { @Override public String toString() { return "Fixture[REDACTED]"; } }
}
