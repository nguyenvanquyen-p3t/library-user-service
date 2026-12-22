package com.library.userservice.internal;

import com.library.userservice.security.InternalService;
import com.library.userservice.internal.service.UserMembershipAudit;
import com.library.userservice.security.*;
import com.library.userservice.user.persistence.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** HTTP, commit và khóa PostgreSQL thật; chỉ UserDB_test, RSA tạm. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "debug=false")
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class InternalUserMembershipIntegrationTests extends UserSecurityTestKeys {
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper mapper;
    @Autowired PlatformTransactionManager transactions;
    @Autowired UserAccessTokenService jwt;
    @Autowired RefreshTokenGenerator generator;
    @MockitoSpyBean UserMembershipRepository memberships;
    @MockitoSpyBean UserMembershipAudit audit;
    @MockitoSpyBean Clock clock;
    @LocalServerPort int port;
    final HttpClient client = HttpClient.newHttpClient();
    final List<Integer> ids = new ArrayList<>();
    static final Instant EXPIRY = Instant.parse("2090-12-31T00:00:00.123456Z");

    @AfterEach void cleanup() {
        reset(memberships, audit, clock);
        for (int id : ids) {
            jdbc.update("DELETE FROM \"DepositHolds\" WHERE \"UserId\"=?", id);
            jdbc.update("DELETE FROM \"Users\" WHERE \"Id\"=?", id);
        }
    }

    @Test void setsExtendsShortensAndDowngradesKeepingExpiryAndNoopTimestamp() throws Exception {
        var admin = fixture("ADMIN"); var reader = fixture("READER");
        var initial = user(reader.id());
        changeOk(admin, reader.id(), "FREE", null, null);
        assertThat(user(reader.id())).isEqualTo(initial);
        changeOk(admin, reader.id(), "VIP", "2090-12-31T07:00:00.123456789+07:00", EXPIRY);
        var vip = user(reader.id());
        assertThat(instant(vip.get("UpdatedAt"))).isAfter(instant(initial.get("UpdatedAt")));
        changeOk(admin, reader.id(), "VIP", EXPIRY.toString(), EXPIRY);
        assertThat(user(reader.id())).isEqualTo(vip);
        changeOk(admin, reader.id(), "VIP", EXPIRY.plusSeconds(86400).toString(), EXPIRY.plusSeconds(86400));
        changeOk(admin, reader.id(), "VIP", EXPIRY.toString(), EXPIRY);
        changeOk(admin, reader.id(), "FREE", null, EXPIRY);
        var free = user(reader.id()); changeOk(admin, reader.id(), "FREE", null, EXPIRY);
        assertThat(user(reader.id())).isEqualTo(free);
        var summary = data(request("GET", "/api/v1/internal/users/" + reader.id(), null, null, null));
        assertThat(summary.path("membershipTier").asText()).isEqualTo("FREE");
        assertThat(summary.path("vipExpiredAt").asText()).isEqualTo(EXPIRY.toString());
        verify(audit, times(7)).record(eq(InternalService.ADMIN), any(), eq(admin.id()), any(), any(), eq("Hỗ trợ"), any());
    }

    @Test void onlyReaderRequiredAndBannedMultiRoleSelfAndAdminTargetsAreAllowed() throws Exception {
        var admin = fixture("ADMIN", "READER"); var other = fixture("ADMIN", "READER");
        var banned = fixture("READER", "LIBRARIAN");
        jdbc.update("UPDATE \"Users\" SET \"Status\"='BANNED' WHERE \"Id\"=?", banned.id());
        for (var target : List.of(admin, other, banned)) changeOk(admin, target.id(), "VIP", EXPIRY.toString(), EXPIRY);
        assertThat(user(banned.id()).get("Status")).isEqualTo("BANNED");
        var nonReader = fixture("LIBRARIAN"); var noRoles = fixture();
        code(change(admin, nonReader.id(), "FREE", null), 403, "ACCESS_DENIED");
        code(change(admin, noRoles.id(), "FREE", null), 403, "ACCESS_DENIED");
        code(change(admin, Integer.MAX_VALUE, "FREE", null), 404, "USER_NOT_FOUND");
    }

    @Test void realTransactionPreservesOtherUserFieldsWalletHoldsRolesIdentitiesSessionsAndTokens() throws Exception {
        var admin = fixture("ADMIN"); var reader = fixture("READER"); var other = fixture("READER");
        jdbc.update("UPDATE \"Wallets\" SET \"AvailableBalance\"=65000, \"HeldBalance\"=50000 WHERE \"UserId\"=?", reader.id());
        jdbc.update("INSERT INTO \"DepositHolds\" (\"UserId\",\"BorrowReference\",\"OriginalAmount\",\"RemainingAmount\") VALUES (?,?,50000,50000)", reader.id(), UUID.randomUUID().toString());
        jdbc.update("INSERT INTO \"UserIdentities\" (\"UserId\",\"Provider\",\"ProviderUserId\") VALUES (?,'GOOGLE',?)", reader.id(), UUID.randomUUID().toString());
        var before = user(reader.id()); var related = related(reader.id()); var otherBefore = user(other.id());
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isFalse();
            assertThat(jdbc.queryForObject("SHOW transaction_isolation", String.class)).isEqualTo("read committed");
            return call.callRealMethod();
        }).when(memberships).update(eq(reader.id()), anyString(), any());
        changeOk(admin, reader.id(), "VIP", EXPIRY.toString(), EXPIRY);
        var after = user(reader.id());
        for (String field : before.keySet()) if (!Set.of("MembershipTier", "VipExpiredAt", "UpdatedAt").contains(field))
            assertThat(after.get(field)).as(field).isEqualTo(before.get(field));
        assertThat(related(reader.id())).isEqualTo(related); assertThat(user(other.id())).isEqualTo(otherBefore);
        var profile = data(request("GET", "/api/v1/users/me", null, "Authorization", "Bearer " + reader.access()));
        assertThat(profile.path("membershipTier").asText()).isEqualTo("VIP");
        assertThat(profile.path("vipExpiredAt").asText()).isEqualTo(EXPIRY.toString());
        var summary = data(request("GET", "/api/v1/internal/users/" + reader.id(), null, null, null));
        assertThat(summary.path("membershipTier").asText()).isEqualTo("VIP");
        var introspection = request("POST", "/api/v1/internal/oauth2/introspect", "token=" + reader.access(), null, null);
        assertThat(mapper.readTree(introspection.body()).path("active").asBoolean()).isTrue();
    }

    @Test void writeAndCommitFailuresRollbackAndNeverAudit() throws Exception {
        var admin = fixture("ADMIN"); var reader = fixture("READER"); var before = user(reader.id());
        for (boolean commitFailure : List.of(false, true)) {
            doAnswer(call -> {
                var result = call.callRealMethod();
                if (!commitFailure) throw new DataAccessResourceFailureException("private-membership-fixture");
                jdbc.execute("CREATE TEMP TABLE membership_commit_fixture (id integer UNIQUE DEFERRABLE INITIALLY DEFERRED) ON COMMIT DROP");
                jdbc.update("INSERT INTO membership_commit_fixture VALUES (1),(1)"); return result;
            }).when(memberships).update(eq(reader.id()), anyString(), any());
            code(change(admin, reader.id(), "VIP", EXPIRY.toString()), commitFailure ? 500 : 503, commitFailure ? "INTERNAL_ERROR" : "SERVICE_UNAVAILABLE");
            assertThat(user(reader.id())).isEqualTo(before); verifyNoInteractions(audit); reset(memberships);
        }
    }

    @Test void auditSeesCommittedStateAndItsFailureDoesNotChangeSuccess() throws Exception {
        var admin = fixture("ADMIN"); var reader = fixture("READER");
        doAnswer(call -> {
            var observer = new TransactionTemplate(transactions);
            observer.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            assertThat(observer.execute(tx -> user(reader.id())).get("MembershipTier")).isEqualTo("VIP");
            assertThat(call.getArgument(5, String.class)).isEqualTo("Hỗ trợ");
            throw new IllegalStateException("private-membership-fixture");
        }).when(audit).record(eq(InternalService.ADMIN), any(), eq(admin.id()), any(), any(), anyString(), any());
        changeOk(admin, reader.id(), "VIP", EXPIRY.toString(), EXPIRY);
        verify(audit).record(eq(InternalService.ADMIN), any(), eq(admin.id()), any(), any(), eq("Hỗ trợ"), any());
    }

    @Test void actorLosingValidityWhileWaitingCannotWrite() throws Exception {
        for (String variant : List.of("revoke", "expire", "jwt", "role", "ban")) {
            var reader = fixture("READER"); var admin = fixture("ADMIN"); var before = user(reader.id());
            if (variant.equals("expire")) jdbc.update("UPDATE \"UserSessions\" SET \"ExpiresAt\"=CURRENT_TIMESTAMP+INTERVAL '60 seconds' WHERE \"Id\"=?", admin.sid());
            withTargetLock(reader.id(), () -> change(admin, reader.id(), "VIP", EXPIRY.toString()), () -> {
                if (variant.equals("revoke")) jdbc.update("UPDATE \"UserSessions\" SET \"RevokedAt\"=statement_timestamp(),\"RevocationReason\"='LOGOUT' WHERE \"Id\"=?", admin.sid());
                if (variant.equals("expire")) doReturn(instant(jdbc.queryForMap("SELECT \"ExpiresAt\" FROM \"UserSessions\" WHERE \"Id\"=?", admin.sid()).get("ExpiresAt"))).when(clock).instant();
                if (variant.equals("jwt")) doReturn(jwt.verify(admin.access()).getExpiresAt().plusSeconds(30)).when(clock).instant();
                if (variant.equals("role")) jdbc.update("DELETE FROM \"UserRoles\" WHERE \"UserId\"=?", admin.id());
                if (variant.equals("ban")) jdbc.update("UPDATE \"Users\" SET \"Status\"='BANNED' WHERE \"Id\"=?", admin.id());
            }, response -> code(response, variant.equals("role") || variant.equals("ban") ? 403 : 401,
                    variant.equals("role") || variant.equals("ban") ? "ACCESS_DENIED" : "ADMIN_ACTOR_INVALID"));
            assertThat(user(reader.id())).isEqualTo(before); reset(clock);
        }
        verifyNoInteractions(memberships, audit);
    }

    @Test void expiryIsCheckedAfterWaitingForLockIncludingExactBoundary() throws Exception {
        var admin = fixture("ADMIN"); var reader = fixture("READER"); var before = user(reader.id());
        var soon = Instant.now().plusSeconds(60).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        withTargetLock(reader.id(), () -> change(admin, reader.id(), "VIP", soon.toString()),
                () -> doReturn(soon).when(clock).instant(), response -> {
                    code(response, 400, "VALIDATION_ERROR");
                    assertThat(data(response).path("errors").get(0).path("code").asText()).isEqualTo("OUT_OF_RANGE");
                });
        assertThat(user(reader.id())).isEqualTo(before); verifyNoInteractions(memberships, audit);
    }

    @Test void twoMembershipChangesAreSerializedAndFreePreservesLatestExpiry() throws Exception {
        var admin = fixture("ADMIN"); var reader = fixture("READER");
        var written = new CountDownLatch(1); var release = new CountDownLatch(1);
        doAnswer(call -> { var result = call.callRealMethod(); written.countDown(); await(release); return result; })
                .when(memberships).update(eq(reader.id()), eq("VIP"), any());
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> change(admin, reader.id(), "VIP", EXPIRY.toString()));
            try {
                assertThat(written.await(10, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit(() -> change(admin, reader.id(), "FREE", null)); waitForUserLock(); release.countDown();
                code(first.get(15, TimeUnit.SECONDS), 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
                code(second.get(15, TimeUnit.SECONDS), 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
            } finally { release.countDown(); }
        }
        assertThat(user(reader.id()).get("MembershipTier")).isEqualTo("FREE");
        assertThat(instant(user(reader.id()).get("VipExpiredAt"))).isEqualTo(EXPIRY);
    }

    @Test void membershipAndStatusSerializeWithoutLosingEachOthersChanges() throws Exception {
        var admin = fixture("ADMIN"); var reader = fixture("READER");
        var written = new CountDownLatch(1); var release = new CountDownLatch(1);
        doAnswer(call -> { var result = call.callRealMethod(); written.countDown(); await(release); return result; })
                .when(memberships).update(eq(reader.id()), eq("VIP"), any());
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var membership = executor.submit(() -> change(admin, reader.id(), "VIP", EXPIRY.toString()));
            try {
                assertThat(written.await(10, TimeUnit.SECONDS)).isTrue();
                var status = executor.submit(() -> request("PATCH", "/api/v1/internal/users/" + reader.id() + "/status", "{\"status\":\"BANNED\"}", "X-Admin-Access-Token", admin.access()));
                waitForUserLock(); release.countDown(); code(membership.get(15, TimeUnit.SECONDS), 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
                code(status.get(15, TimeUnit.SECONDS), 200, "USER_STATUS_UPDATE_SUCCESS");
            } finally { release.countDown(); }
        }
        assertThat(user(reader.id()).get("Status")).isEqualTo("BANNED");
        assertThat(user(reader.id()).get("MembershipTier")).isEqualTo("VIP");
        changeOk(admin, reader.id(), "FREE", null, EXPIRY);
        assertThat(user(reader.id()).get("Status")).isEqualTo("BANNED");
    }

    @Test void twoAdminsCanChangeEachOtherWithoutDeadlock() throws Exception {
        var first = fixture("ADMIN", "READER"); var second = fixture("ADMIN", "READER"); var gate = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = executor.submit(() -> { await(gate); return change(first, second.id(), "VIP", EXPIRY.toString()); });
            var b = executor.submit(() -> { await(gate); return change(second, first.id(), "VIP", EXPIRY.toString()); });
            gate.countDown(); code(a.get(15, TimeUnit.SECONDS), 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
            code(b.get(15, TimeUnit.SECONDS), 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
        }
    }

    Fixture fixture(String... roleNames) {
        String name = "membership-" + UUID.randomUUID();
        int id = jdbc.queryForObject("INSERT INTO \"Users\" (\"UserName\",\"Email\",\"FullName\") VALUES (?,?,'Membership Fixture') RETURNING \"Id\"", Integer.class, name, name + "@example.com");
        ids.add(id);
        for (String role : roleNames) jdbc.update("INSERT INTO \"UserRoles\" SELECT ?,\"Id\" FROM \"Roles\" WHERE \"Name\"=?", id, role);
        UUID sid = UUID.randomUUID();
        jdbc.update("INSERT INTO \"UserSessions\" (\"Id\",\"UserId\",\"ExpiresAt\") VALUES (?,?,CURRENT_TIMESTAMP+INTERVAL '30 days')", sid, id);
        String refresh = generator.generate();
        jdbc.update("INSERT INTO \"RefreshTokens\" (\"UserId\",\"SessionId\",\"TokenHash\",\"ExpiresAt\") VALUES (?,?,?,CURRENT_TIMESTAMP+INTERVAL '7 days')", id, sid, generator.hash(refresh));
        return new Fixture(id, sid, jwt.issue(id, sid));
    }
    HttpResponse<String> change(Fixture actor, int id, String tier, String expiry) throws Exception {
        var body = new LinkedHashMap<String, Object>(); body.put("membershipTier", tier); body.put("reason", "  Hỗ trợ  ");
        if (expiry != null) body.put("vipExpiredAt", expiry);
        return request("PATCH", "/api/v1/internal/users/" + id + "/membership", mapper.writeValueAsString(body), "X-Admin-Access-Token", actor.access());
    }
    void changeOk(Fixture actor, int id, String tier, String expiry, Instant expected) throws Exception {
        var response = change(actor, id, tier, expiry); code(response, 200, "USER_MEMBERSHIP_UPDATE_SUCCESS");
        var result = data(response); assertThat(result.size()).isEqualTo(3); assertThat(result.path("id").asInt()).isEqualTo(id);
        assertThat(result.path("membershipTier").asText()).isEqualTo(tier);
        if (expected == null) assertThat(result.path("vipExpiredAt").isNull()).isTrue();
        else assertThat(result.path("vipExpiredAt").asText()).isEqualTo(expected.toString());
    }
    HttpResponse<String> request(String method, String path, String body, String header, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).timeout(Duration.ofSeconds(20));
        if (path.startsWith("/api/v1/internal/")) builder.header(KEY_HEADER, ADMIN_KEY);
        if (header != null) builder.header(header, token);
        if (body != null) builder.header("Content-Type", path.endsWith("introspect") ? "application/x-www-form-urlencoded" : "application/json");
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
    void code(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(mapper.readTree(response.body()).path("messageCode").asText()).isEqualTo(code);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(response.body()).doesNotContain("private-membership-fixture", "PasswordHash", "TokenHash");
    }
    tools.jackson.databind.JsonNode data(HttpResponse<String> response) throws Exception { return mapper.readTree(response.body()).path("data"); }
    Map<String, Object> user(int id) { return jdbc.queryForMap("SELECT * FROM \"Users\" WHERE \"Id\"=?", id); }
    List<Object> related(int id) {
        var result = new ArrayList<Object>();
        for (String table : List.of("Wallets", "DepositHolds", "WalletTransactions", "UserSessions", "RefreshTokens", "UserRoles", "UserIdentities"))
            result.add(jdbc.queryForList("SELECT * FROM \"" + table + "\" WHERE \"UserId\"=?", id));
        return result;
    }
    Instant instant(Object value) { return ((java.sql.Timestamp) value).toInstant(); }
    void withTargetLock(int id, Callable<HttpResponse<String>> call, Runnable whileWaiting, CheckedResponse check) throws Exception {
        var locked = new CountDownLatch(1); var release = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var blocker = executor.submit(() -> new TransactionTemplate(transactions).execute(tx -> {
                jdbc.queryForObject("SELECT \"Id\" FROM \"Users\" WHERE \"Id\"=? FOR UPDATE", Integer.class, id);
                locked.countDown(); await(release); return null;
            }));
            try {
                assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
                var pending = executor.submit(call); waitForUserLock(); whileWaiting.run(); release.countDown();
                check.accept(pending.get(15, TimeUnit.SECONDS)); blocker.get(15, TimeUnit.SECONDS);
            } finally { release.countDown(); }
        }
    }
    void waitForUserLock() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE datname=current_database() AND pid<>pg_backend_pid() AND wait_event_type='Lock' AND query LIKE '%Users%' AND query LIKE '%for%update%')", Boolean.class))) return;
            Thread.sleep(20);
        }
        fail("Không quan sát được chờ khóa user");
    }
    void await(CountDownLatch latch) {
        try { if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("fixture-timeout"); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException("fixture-interrupted"); }
    }
    interface CheckedResponse { void accept(HttpResponse<String> response) throws Exception; }
    record Fixture(int id, UUID sid, String access) { @Override public String toString() { return "Fixture[REDACTED]"; } }
}
