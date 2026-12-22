package com.library.userservice.internal;

import com.library.userservice.internal.persistence.InternalStatisticsRepository;
import com.library.userservice.security.UserSecurityTestKeys;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"debug=false",
        "app.wallet.top-up.expiration-enabled=false", "app.membership.purchase.expiration-enabled=false"})
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class InternalStatisticsIntegrationTests extends UserSecurityTestKeys {
    private static final Instant NOW = Instant.parse("2024-03-01T01:30:00Z");
    private static final String HOUR = "?from=2024-03-01&to=2024-03-01&granularity=HOUR";
    private static final String WEEK = "?from=2024-02-01&to=2024-02-29&granularity=WEEK";
    private static final String MONTH = "?from=2024-01-01&to=2024-12-31&granularity=MONTH";
    private static final String DAY = "?from=2024-02-26&to=2024-03-03&granularity=DAY";
    private final HttpClient http = HttpClient.newHttpClient();
    private final List<Integer> ids = new ArrayList<>();
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper mapper;
    @MockitoSpyBean InternalStatisticsRepository repository;
    @MockitoSpyBean Clock clock;

    @BeforeEach void freeze() { doReturn(NOW).when(clock).instant(); }

    @AfterEach void cleanup() {
        reset(repository, clock);
        for (int id : ids) {
            jdbc.update("DELETE FROM \"MembershipPurchases\" WHERE \"UserId\"=?", id);
            jdbc.update("DELETE FROM \"Users\" WHERE \"Id\"=?", id);
        }
    }

    @Test void countsEachAccountOnceAndKeepsMembershipCurrentAcrossPeriods() throws Exception {
        var before = report("users", HOUR);
        int banned = user(NOW, "VIP", NOW.plusSeconds(1), "READER", "ADMIN", "LIBRARIAN");
        jdbc.update("UPDATE \"Users\" SET \"Status\"='BANNED' WHERE \"Id\"=?", banned);
        user(NOW, "VIP", NOW, "READER");
        user(NOW, "VIP", NOW.minusSeconds(1), "READER");
        user(NOW, "VIP", null, "READER");
        user(NOW, "FREE", NOW.plusSeconds(1), "READER");
        user(NOW, "VIP", NOW.plusSeconds(1));
        var data = report("users", HOUR);
        delta(before, data, "/totalUsers", 6);
        delta(before, data, "/activeUsers", 5);
        delta(before, data, "/bannedUsers", 1);
        delta(before, data, "/usersByRole/READER", 5);
        delta(before, data, "/usersByRole/ADMIN", 1);
        delta(before, data, "/usersByRole/LIBRARIAN", 1);
        delta(before, data, "/membership/totalReaders", 5);
        delta(before, data, "/membership/free", 4);
        delta(before, data, "/membership/vipActive", 1);
        delta(before, data, "/membership/vipExpired", 2);
        assertThat(data.at("/membership/vipPercentage").isNumber()).isTrue();
        assertThat(data.path("newUsers").asLong()).isEqualTo(6);
        var previous = report("users", WEEK);
        for (var field : List.of("totalUsers", "activeUsers", "bannedUsers", "membership", "usersByRole"))
            assertThat(previous.path(field)).isEqualTo(data.path(field));
        assertThat(previous.path("newUsers").asLong()).isZero();
    }

    @Test void deletionExcludesAccountFromCountsAndSeriesButKeepsRevenue() throws Exception {
        var before = report("users", HOUR);
        int id = user(NOW, "FREE", null, "READER");
        purchase(id, "SUCCEEDED", 50000, NOW);
        var revenue = report("membership-revenue", HOUR);
        jdbc.update("UPDATE \"Users\" SET \"Status\"='DELETED' WHERE \"Id\"=?", id);
        assertThat(report("users", HOUR)).isEqualTo(before);
        assertThat(report("membership-revenue", HOUR)).isEqualTo(revenue);
    }

    @Test void partitionsBothSeriesAtVietnamMidnightAndExactHour() throws Exception {
        for (var time : List.of("2024-01-31T17:00:00Z", "2024-02-29T16:59:59.999999Z", "2024-02-29T17:00:00Z",
                "2024-03-01T00:59:59.999999Z", "2024-03-01T01:00:00Z", NOW.toString(), "2024-03-01T01:30:00.000001Z")) {
            var at = Instant.parse(time);
            purchase(user(at, "FREE", null), "SUCCEEDED", 50000, at);
        }
        for (var path : List.of("users", "membership-revenue")) {
            boolean users = path.equals("users");
            var field = users ? "/newUsers" : "/successfulOrders";
            var data = report(path, HOUR);
            assertThat(data.at(field).asLong()).isEqualTo(4);
            assertThat(data.path("series").size()).isEqualTo(24);
            assertThat(data.at("/series/0" + field).asLong()).isEqualTo(1);
            assertThat(data.at("/series/7" + field).asLong()).isEqualTo(1);
            assertThat(data.at("/series/8" + field).asLong()).isEqualTo(2);
            assertThat(data.at("/series/8/from").asText()).isEqualTo("2024-03-01T01:00:00Z");
            assertThat(data.at("/series/8/isFuture").isBoolean()).isTrue();
            assertThat(data.at("/series/8/isFuture").asBoolean()).isFalse();
            assertThat(data.at("/series/9/isFuture").asBoolean()).isTrue();
            assertThat(data.at("/series/9" + field).isNull()).isTrue();
            if (!users) {
                assertThat(data.at("/series/9/revenue").isNull()).isTrue();
                assertThat(data.at("/series/1/revenue").asText()).isEqualTo("0");
            }
            var feb = report(path, WEEK);
            assertThat(feb.at(field).asLong()).isEqualTo(2);
            assertThat(feb.at("/series/0" + field).asLong()).isEqualTo(1);
            assertThat(feb.at("/series/4" + field).asLong()).isEqualTo(1);
            assertThat(report(path, DAY).at("/series/3" + field).asLong()).isEqualTo(1);
            assertThat(report(path, MONTH).at("/series/2" + field).asLong()).isEqualTo(4);
        }
    }

    @Test void usesOnlySuccessfulOrdersByApplicationTimeAndPreservesLargeTotals() throws Exception {
        int id = user(NOW, "VIP", NOW.plusSeconds(1), "READER");
        for (var status : List.of("EXPIRED", "CANCELLED", "FAILED", "PENDING"))
            purchase(id, status, 100, null);
        assertThat(report("membership-revenue", HOUR).path("totalRevenue").asText()).isEqualTo("0");
        purchase(id, "SUCCEEDED", Long.MAX_VALUE, NOW);
        purchase(id, "SUCCEEDED", 1, NOW);
        jdbc.update("UPDATE \"Users\" SET \"MembershipTier\"='FREE', \"Status\"='BANNED' WHERE \"Id\"=?", id);
        var data = report("membership-revenue", HOUR);
        assertThat(data.path("currency").asText()).isEqualTo("VND");
        assertThat(data.path("successfulOrders").asLong()).isEqualTo(2);
        assertThat(data.path("totalRevenue").isString()).isTrue();
        assertThat(data.path("totalRevenue").asText()).isEqualTo("9223372036854775808");
        assertThat(data.at("/revenueByTier/FREE").asText()).isEqualTo("0");
        assertThat(data.at("/revenueByTier/VIP")).isEqualTo(data.path("totalRevenue"));
        assertThat(data.at("/series/8/revenue")).isEqualTo(data.path("totalRevenue"));
        assertThat(report("membership-revenue", WEEK).path("successfulOrders").asLong()).isZero();
    }

    @Test void readsOneSnapshotWhileAnotherTransactionCommits() throws Exception {
        var before = report("users", HOUR);
        doAnswer(call -> {
            var overview = call.callRealMethod();
            checkTransaction();
            try (var writer = Executors.newSingleThreadExecutor()) {
                writer.submit(() -> user(NOW, "FREE", null)).get(5, TimeUnit.SECONDS);
            }
            return overview;
        }).when(repository).overview(NOW);
        assertThat(report("users", HOUR)).isEqualTo(before);
        reset(repository);
        var after = report("users", HOUR);
        delta(before, after, "/totalUsers", 1);
        delta(before, after, "/newUsers", 1);
        doAnswer(call -> {
            checkTransaction();
            return call.callRealMethod();
        }).when(repository).revenue(any());
        report("membership-revenue", HOUR);
    }

    private void checkTransaction() {
        assertThat(jdbc.queryForObject("SHOW transaction_isolation", String.class)).isEqualTo("repeatable read");
        assertThat(jdbc.queryForObject("SHOW transaction_read_only", String.class)).isEqualTo("on");
    }

    private void delta(JsonNode before, JsonNode after, String field, long amount) {
        assertThat(after.at(field).asLong() - before.at(field).asLong()).as(field).isEqualTo(amount);
    }

    private int user(Instant created, String tier, Instant expiry, String... roles) {
        String name = "stats-" + UUID.randomUUID();
        int id = jdbc.queryForObject("""
                INSERT INTO "Users" ("UserName","Email","FullName","CreatedAt","MembershipTier","VipExpiredAt")
                VALUES (?,?,'Test',?,?,?) RETURNING "Id"
                """, Integer.class, name, name + "@example.com", Timestamp.from(created), tier,
                expiry == null ? null : Timestamp.from(expiry));
        ids.add(id);
        for (var role : roles)
            jdbc.update("INSERT INTO \"UserRoles\" SELECT ?, \"Id\" FROM \"Roles\" WHERE \"Name\"=?", id, role);
        return id;
    }

    private void purchase(int id, String status, long price, Instant applied) {
        jdbc.update("""
                INSERT INTO "MembershipPurchases" ("Id","UserId","PackageId","Price","DurationDays","Status","PaymentSource",
                    "PaymentTransactionId","CreatedAt","AppliedAt","IdempotencyKey","ExpiresAt","PaymentUrl")
                VALUES (?,?,'vip',?,30,?,'VNPAY',?,TIMESTAMPTZ '2024-01-01 00:00:00Z',?,?,TIMESTAMPTZ '2024-01-01 00:15:00Z','test')
                """, UUID.randomUUID(), id, price, status, applied == null ? null : UUID.randomUUID().toString(),
                applied == null ? null : Timestamp.from(applied), UUID.randomUUID());
    }

    private JsonNode report(String path, String query) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + "/api/v1/internal/stats/" + path + query);
        var response = http.send(HttpRequest.newBuilder(uri).header(KEY_HEADER, ADMIN_KEY).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        var body = mapper.readTree(response.body());
        assertThat(body.path("messageCode").asText()).isEqualTo(path.equals("users")
                ? "USER_STATISTICS_SUCCESS" : "MEMBERSHIP_REVENUE_STATISTICS_SUCCESS");
        return body.path("data");
    }
}
