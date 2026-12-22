package com.library.userservice.session;

import com.library.userservice.security.RefreshTokenGenerator;
import com.library.userservice.security.UserAccessTokenService;
import com.library.userservice.security.UserSecurityTestKeys;
import com.library.userservice.session.persistence.SessionCleanupRepository;
import com.library.userservice.session.service.SessionCleanupJob;
import com.library.userservice.session.service.SessionCleanupService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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

import static com.library.userservice.session.persistence.SessionCleanupRepository.Phase.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "debug=false", "spring.config.import=", "app.wallet.top-up.expiration-enabled=false",
        "app.membership.purchase.expiration-enabled=false"})
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class SessionCleanupIntegrationTests extends UserSecurityTestKeys {
    // Tác vụ quét toàn bảng. Chỉ dùng schema ngẫu nhiên do nhóm test này tạo.
    private static final String SCHEMA = "cleanup_" + UUID.randomUUID().toString().replace("-", "");
    private static final String SESSIONS_PATH = "/api/v1/users/me/sessions";
    @Autowired JdbcTemplate jdbc;
    @Autowired SessionCleanupService service;
    @Autowired RefreshTokenGenerator generator;
    @Autowired UserAccessTokenService jwt;
    @Autowired JsonMapper mapper;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean SessionCleanupRepository repository;
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private final Instant seven = now.minus(Duration.ofDays(7));
    private final Instant thirty = now.minus(Duration.ofDays(30));
    private SessionCleanupJob job;
    private int owner;

    @DynamicPropertySource
    static void isolate(DynamicPropertyRegistry registry) {
        registry.add("spring.flyway.schemas", () -> SCHEMA);
        registry.add("spring.flyway.default-schema", () -> SCHEMA);
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET search_path TO " + SCHEMA);
    }

    @BeforeEach void setup() {
        assertThat(jdbc.queryForObject("SELECT current_schema()", String.class)).isEqualTo(SCHEMA);
        owner = user();
        job = new SessionCleanupJob(service, Clock.fixed(now, ZoneOffset.UTC));
    }

    @AfterEach void cleanup() {
        jdbc.update("DELETE FROM \"" + SCHEMA + "\".\"Users\"");
    }

    @AfterAll static void dropSchema(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("DROP SCHEMA IF EXISTS \"" + SCHEMA + "\" CASCADE");
    }

    @Test void boundaryUsesEarlierOfRevocationAndExpiryAndPreservesHistory() {
        var active = session(owner, now.plusSeconds(1), null);
        var recent = session(owner, seven.plus(1, ChronoUnit.MICROS), null);
        var atSeven = session(owner, seven, null);
        var revoked = session(owner, now.plusSeconds(3600), seven);
        var lateRevocation = session(owner, seven, seven.plusSeconds(1));
        var middle = session(owner, now.minus(Duration.ofDays(15)), null);
        var beforeThirty = session(owner, thirty.plus(1, ChronoUnit.MICROS), null);
        var atThirty = session(owner, thirty, null);
        var early = session(owner, seven, thirty);
        for (var id : new UUID[]{active, recent, atSeven, revoked, lateRevocation, middle, beforeThirty, atThirty, early})
            chain(id, 2);
        var metadata = jdbc.queryForList("SELECT * FROM \"UserSessions\" WHERE \"Id\" IN (?, ?, ?) ORDER BY \"Id\"",
                active, recent, revoked);
        var history = jdbc.queryForList("""
                SELECT "Id", "SessionId", "ReplacedByTokenId", "RevokedAt" FROM "RefreshTokens"
                WHERE "SessionId" IN (?, ?) ORDER BY "Id"
                """, active, recent);
        assertThat(service.cleanBatch(SESSIONS, now, null).deleted()).isZero();
        job.run();
        assertThat(jdbc.queryForList("SELECT \"Id\" FROM \"UserSessions\"", UUID.class))
                .containsExactlyInAnyOrder(active, recent, atSeven, revoked, lateRevocation, middle, beforeThirty);
        assertThat(jdbc.queryForList("SELECT * FROM \"UserSessions\" WHERE \"Id\" IN (?, ?, ?) ORDER BY \"Id\"",
                active, recent, revoked)).isEqualTo(metadata);
        assertThat(jdbc.queryForList("""
                SELECT "Id", "SessionId", "ReplacedByTokenId", "RevokedAt" FROM "RefreshTokens" ORDER BY "Id"
                """)).isEqualTo(history);
    }

    @Test void wholeChainAndMultipleBatchesForOneOwnerIncludingMissedRun() {
        var first = session(owner, thirty, null);
        chain(first, 105);
        assertThat(service.cleanBatch(REFRESH_TOKENS, now, null).deleted()).isEqualTo(105);
        assertThat(hasSession(first)).isTrue();
        for (int i = 0; i < 103; i++) chain(session(owner, thirty.minusSeconds(10), null), 1);
        assertThat(service.cleanBatch(REFRESH_TOKENS, now, null).deleted()).isEqualTo(100);
        job.run();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM \"UserSessions\"", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM \"RefreshTokens\"", Integer.class)).isZero();
        job.run();
        assertThat(hasSession(first)).isFalse();
    }

    @Test void skipsLockedOwnersAndSessionsAndRevisitsThemOnNextRun() {
        var lockedOwner = session(owner, thirty, null);
        var lockedSession = session(user(), thirty, null);
        var free = session(user(), thirty, null);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT \"Id\" FROM \"Users\" WHERE \"Id\" = ? FOR UPDATE", Integer.class, owner);
            jdbc.queryForObject("SELECT \"Id\" FROM \"UserSessions\" WHERE \"Id\" = ? FOR UPDATE", UUID.class, lockedSession);
            job.run();
            assertThat(hasSession(free)).isFalse();
            assertThat(hasSession(lockedOwner)).isTrue();
            assertThat(hasSession(lockedSession)).isTrue();
        });
        job.run();
        assertThat(hasSession(lockedOwner)).isFalse();
        assertThat(hasSession(lockedSession)).isFalse();
    }

    @Test void rollbackOnDeleteOrCommitPreservesEarlierCommitsAndRetryFinishes() {
        var target = session(owner, thirty, null);
        chain(target, 3);
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("rollback");
        }).when(repository).deleteBatch(eq(REFRESH_TOKENS), any(), isNull(), anyInt());
        job.run();
        assertThat(tokenCount(target)).isEqualTo(3);
        reset(repository);
        doAnswer(call -> {
            var batch = call.callRealMethod();
            jdbc.execute("CREATE TEMP TABLE fail_commit (id int UNIQUE DEFERRABLE INITIALLY DEFERRED) ON COMMIT DROP");
            jdbc.update("INSERT INTO fail_commit VALUES (1), (1)");
            return batch;
        }).when(repository).deleteBatch(eq(SESSIONS), any(), isNull(), anyInt());
        job.run();
        assertThat(tokenCount(target)).isZero();
        assertThat(hasSession(target)).isTrue();
        reset(repository);
        job.run();
        assertThat(hasSession(target)).isFalse();
    }

    @Test void secondWorkerSkipsOwnerDuringCleanupAndActiveRefreshAndLogoutRemainUsable() throws Exception {
        var old = session(owner, seven, null);
        chain(old, 2);
        var refresh = chain(session(owner, now.plusSeconds(3600), null), 1);
        var logout = chain(session(owner, now.plusSeconds(3600), null), 1);
        var deleted = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            var batch = (SessionCleanupRepository.Batch) call.callRealMethod();
            if (batch.deleted() > 0) {
                deleted.countDown();
                assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            }
            return batch;
        }).when(repository).deleteBatch(eq(REFRESH_TOKENS), any(), isNull(), anyInt());
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var worker = executor.submit(job::run);
            try {
                assertThat(deleted.await(10, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit(() -> service.cleanBatch(REFRESH_TOKENS, now, null));
                assertThat(second.get(5, TimeUnit.SECONDS).next()).isNull();
                var renewing = executor.submit(() -> auth("refresh", refresh, 200));
                var leaving = executor.submit(() -> auth("logout", logout, 200));
                awaitWaitingWriters();
                release.countDown();
                assertThat(renewing.get(10, TimeUnit.SECONDS)).isEqualTo("TOKEN_REFRESH_SUCCESS");
                assertThat(leaving.get(10, TimeUnit.SECONDS)).isEqualTo("LOGOUT_SUCCESS");
                worker.get(10, TimeUnit.SECONDS);
                assertThat(tokenCount(old)).isZero();
            } finally { release.countDown(); }
        }
    }

    @Test void httpContractsBeforeAndAfterEachPhase() throws Exception {
        var caller = session(owner, now.plusSeconds(3600), null);
        var access = jwt.issue(owner, caller);
        var target = session(owner, thirty, null);
        var missingAccess = jwt.issue(owner, target);
        var old = chain(target, 2);
        var live = session(owner, now.plusSeconds(3600), null);
        var rotated = chain(live, 2);
        assertThat(sessions("GET", "", access, 200).path("data").path("totalElements").asInt()).isEqualTo(2);
        assertThat(sessions("DELETE", "/" + target, access, 200).path("messageCode").asText())
                .isEqualTo("SESSION_REVOKE_SUCCESS");
        assertThat(service.cleanBatch(REFRESH_TOKENS, now, null).deleted()).isEqualTo(2);
        assertThat(auth("refresh", old, 401)).isEqualTo("REFRESH_TOKEN_INVALID");
        assertThat(auth("logout", old, 200)).isEqualTo("LOGOUT_SUCCESS");
        assertThat(sessions("DELETE", "/" + target, access, 200).path("messageCode").asText())
                .isEqualTo("SESSION_REVOKE_SUCCESS");
        job.run();
        assertThat(sessions("DELETE", "/" + target, access, 404).path("messageCode").asText())
                .isEqualTo("SESSION_NOT_FOUND");
        assertThat(request("POST", "/api/v1/internal/oauth2/introspect", "token=" + missingAccess, null, 200)
                .path("active").asBoolean(true)).isFalse();
        assertThat(sessions("GET", "", access, 200).path("data").path("totalElements").asInt()).isEqualTo(2);
        assertThat(auth("logout", rotated, 200)).isEqualTo("LOGOUT_SUCCESS");
        assertThat(jdbc.queryForObject("SELECT \"RevocationReason\" FROM \"UserSessions\" WHERE \"Id\" = ?",
                String.class, live)).isEqualTo("LOGOUT");
        session(owner, now.plusSeconds(3600), null);
        assertThat(sessions("POST", "/revoke-others", access, 200).path("data").path("revokedCount").asInt())
                .isEqualTo(1);
    }

    private void awaitWaitingWriters() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()
                    AND wait_event_type = 'Lock' AND query LIKE '%"Users"%'
                    """, Integer.class) >= 2) return;
            Thread.sleep(20);
        }
        fail("Refresh và logout chưa cùng chờ khóa user");
    }

    private int user() {
        var name = "test-" + UUID.randomUUID();
        return jdbc.queryForObject("""
                INSERT INTO "Users" ("UserName", "Email", "FullName") VALUES (?, ?, 'Cleanup Test') RETURNING "Id"
                """, Integer.class, name, name + "@example.com");
    }

    private UUID session(int user, Instant expiry, Instant revoked) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO "UserSessions" ("Id","UserId","CreatedAt","ExpiresAt","RevokedAt","RevocationReason")
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, user, Timestamp.from(expiry.minus(Duration.ofDays(30))), Timestamp.from(expiry),
                revoked == null ? null : Timestamp.from(revoked), revoked == null ? null : "LOGOUT");
        return id;
    }

    private String chain(UUID sid, int count) {
        String first = generator.generate();
        Integer previous = null;
        for (int i = 0; i < count; i++) {
            var expiry = i == count - 1 ? now.plusSeconds(3600) : now.minusSeconds(1);
            int id = jdbc.queryForObject("""
                    INSERT INTO "RefreshTokens" ("UserId","SessionId","TokenHash","CreatedAt","ExpiresAt")
                    VALUES (?, ?, ?, ?, ?) RETURNING "Id"
                    """, Integer.class, owner, sid, generator.hash(i == 0 ? first : generator.generate()),
                    Timestamp.from(expiry.minus(Duration.ofDays(7))), Timestamp.from(expiry));
            if (previous != null) jdbc.update("""
                    UPDATE "RefreshTokens" SET "RevokedAt" = ?, "ReplacedByTokenId" = ? WHERE "Id" = ?
                    """, Timestamp.from(now.minusSeconds(2)), id, previous);
            previous = id;
        }
        return first;
    }

    private boolean hasSession(UUID sid) {
        return jdbc.queryForObject("SELECT EXISTS(SELECT FROM \"UserSessions\" WHERE \"Id\" = ?)", Boolean.class, sid);
    }

    private int tokenCount(UUID sid) {
        return jdbc.queryForObject("SELECT count(*) FROM \"RefreshTokens\" WHERE \"SessionId\" = ?", Integer.class, sid);
    }

    private String auth(String action, String token, int status) throws Exception {
        return request("POST", "/api/v1/auth/" + action, "{\"refreshToken\":\"" + token + "\"}", null, status)
                .path("messageCode").asText();
    }

    private JsonNode sessions(String method, String suffix, String access, int status) throws Exception {
        return request(method, SESSIONS_PATH + suffix, null, access, status);
    }

    private JsonNode request(String method, String path, String body, String access, int status) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(15));
        if (path.startsWith("/api/v1/internal/")) builder.header(KEY_HEADER, GATEWAY_KEY);
        if (access != null) builder.header("Authorization", "Bearer " + access);
        if (body != null) builder.header("Content-Type", body.startsWith("token=")
                ? "application/x-www-form-urlencoded" : "application/json");
        var response = client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(status);
        return mapper.readTree(response.body());
    }
}
