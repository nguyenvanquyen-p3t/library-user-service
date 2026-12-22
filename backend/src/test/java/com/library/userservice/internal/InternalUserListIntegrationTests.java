package com.library.userservice.internal;

import com.library.userservice.security.UserSecurityTestKeys;
import com.library.userservice.user.persistence.InternalUserListRepository;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "debug=false")
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class InternalUserListIntegrationTests extends UserSecurityTestKeys {
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper mapper;
    @MockitoSpyBean InternalUserListRepository users;
    @MockitoSpyBean Clock clock;
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final List<Integer> ids = new ArrayList<>();
    private final String key = UUID.randomUUID().toString().substring(0, 12);
    private static final Instant NOW = Instant.parse("2026-12-16T09:00:00Z");

    @BeforeEach void freezeTime() { doReturn(NOW).when(clock).instant(); }

    @AfterEach void cleanup() {
        reset(users, clock);
        for (int id : ids) {
            jdbc.update("DELETE FROM \"Wallets\" WHERE \"UserId\" = ?", id);
            jdbc.update("DELETE FROM \"Users\" WHERE \"Id\" = ?", id);
        }
    }

    @Test void matchesEachFieldIndependentlyAndKeepsOriginalData() throws Exception {
        String name = Normalizer.normalize("Đặng  Thị Ánh " + key, Normalizer.Form.NFD);
        int id = fixture("user_01", name, "FREE", null);
        jdbc.update("UPDATE \"Users\" SET \"Status\"='BANNED' WHERE \"Id\"=?", id);
        jdbc.update("INSERT INTO \"UserRoles\" SELECT ?, \"Id\" FROM \"Roles\" WHERE \"Name\" IN ('READER','ADMIN')", id);
        var before = jdbc.queryForMap("SELECT * FROM \"Users\" WHERE \"Id\"=?", id);
        for (String keyword : List.of("  ĐẶNG  THỊ ÁNH " + key + "  ", "dang  thi anh " + key,
                "THI ANH " + key, "SẺR_01" + key, "mail" + key + "@EXAMPLE", key)) {
            var data = search(keyword, "");
            assertThat(data.path("totalElements").asLong()).as(keyword).isEqualTo(1);
            var item = data.at("/items/0");
            assertThat(item.size()).isEqualTo(9);
            assertThat(item.path("id").asInt()).isEqualTo(id);
            assertThat(item.path("userName").asText()).isEqualTo("user_01" + key);
            assertThat(item.path("email").asText()).isEqualTo("mail" + key + "@example.com");
            assertThat(item.path("fullName").asText()).isEqualTo(name);
            assertThat(item.path("roles").toString()).isEqualTo("[\"ADMIN\",\"READER\"]");
            assertThat(item.path("status").asText()).isEqualTo("BANNED");
            assertThat(item.path("vipExpiredAt").isNull()).isTrue();
            assertThat(item.path("createdAt").asText()).isEqualTo(NOW.toString());
        }
        assertThat(search("dang thi anh " + key, "").path("totalElements").asLong()).isZero();
        assertThat(jdbc.queryForMap("SELECT * FROM \"Users\" WHERE \"Id\"=?", id)).isEqualTo(before);
    }

    @Test void treatsSpecialCharactersLiterally() throws Exception {
        fixture("first", "Test %_\\' " + key, "FREE", null);
        fixture("second", "Test ABCX\\' " + key, "FREE", null);
        for (String text : List.of("Test %_\\' ", "_\\' ", "%_\\' "))
            assertThat(search(text + key, "").path("totalElements").asLong()).isEqualTo(1);
        assertThat(search("% " + key, "").path("totalElements").asLong()).isZero();
    }

    @Test void filtersEffectiveTierAndRetainsStoredExpiry() throws Exception {
        int vip = fixture("vip", "Nguyễn Văn A", "VIP", NOW.plusSeconds(1));
        fixture("expired", "B", "VIP", NOW.minusSeconds(1));
        fixture("boundary", "C", "VIP", NOW);
        fixture("missing", "D", "VIP", null);
        fixture("manual", "E", "FREE", NOW.plusSeconds(1));
        var active = search(key, "&membershipTier=VIP");
        assertThat(active.path("totalElements").asLong()).isEqualTo(1);
        assertThat(active.at("/items/0/id").asInt()).isEqualTo(vip);
        assertThat(active.at("/items/0/membershipTier").asText()).isEqualTo("VIP");
        var free = search(key, "&membershipTier=FREE");
        assertThat(free.path("totalElements").asLong()).isEqualTo(4);
        for (var item : free.path("items")) assertThat(item.path("membershipTier").asText()).isEqualTo("FREE");
        assertThat(free.at("/items/0/vipExpiredAt").asText()).isEqualTo(NOW.plusSeconds(1).toString());
        assertThat(free.at("/items/2/vipExpiredAt").asText()).isEqualTo(NOW.toString());
        assertThat(search("  ", "&membershipTier=VIP")).isEqualTo(search("", "&membershipTier=VIP"));
        for (var item : search(" ", "&membershipTier=VIP").path("items"))
            assertThat(item.path("membershipTier").asText()).isEqualTo("VIP");
    }

    @Test void ordersBeforePagingAndReturnsEmptyPagesWithoutLosingTotal() throws Exception {
        int first = fixture("a", "A", "FREE", null);
        int second = fixture("b", "B", "FREE", null);
        int oldest = fixture("c", "C", "FREE", null);
        jdbc.update("UPDATE \"Users\" SET \"CreatedAt\"=\"CreatedAt\" - INTERVAL '1 day' WHERE \"Id\"=?", oldest);
        var page = search(key, "&size=2");
        assertThat(page.at("/items/0/id").asInt()).isEqualTo(second);
        assertThat(page.at("/items/0/roles").toString()).isEqualTo("[]");
        assertThat(page.at("/items/1/id").asInt()).isEqualTo(first);
        assertThat(search(key, "&page=1&size=2").at("/items/0/id").asInt()).isEqualTo(oldest);
        var empty = search(key, "&page=2&size=100");
        assertThat(empty.path("items").size()).isZero();
        assertThat(empty.path("page").asInt()).isEqualTo(2);
        assertThat(empty.path("size").asInt()).isEqualTo(100);
        assertThat(empty.path("totalElements").asLong()).isEqualTo(3L);
        assertThat(search("missing" + key, "").path("totalElements").asLong()).isZero();
    }

    @Test void countAndPageUseSameReadOnlySnapshotAcrossConcurrentCommit() throws Exception {
        int id = fixture("first", "First", "FREE", null);
        doAnswer(call -> {
            long total = (long) call.callRealMethod();
            assertThat(jdbc.queryForObject("SHOW transaction_isolation", String.class)).isEqualTo("repeatable read");
            assertThat(jdbc.queryForObject("SHOW transaction_read_only", String.class)).isEqualTo("on");
            try (var writer = Executors.newSingleThreadExecutor()) {
                writer.submit(() -> fixture("later", "Later", "FREE", null)).get(5, TimeUnit.SECONDS);
            }
            return total;
        }).when(users).count(key, null, NOW);
        var data = search(key, "");
        assertThat(data.path("totalElements").asLong()).isEqualTo(1);
        assertThat(data.path("items").size()).isEqualTo(1);
        assertThat(data.at("/items/0/id").asInt()).isEqualTo(id);
        verify(users).count(key, null, NOW);
        reset(users);
        assertThat(search(key, "").path("totalElements").asLong()).isEqualTo(2);
    }

    private int fixture(String prefix, String name, String tier, Instant expiry) {
        String email = (ids.isEmpty() ? "" : prefix) + "mail" + key + "@example.com";
        int id = jdbc.queryForObject("""
                INSERT INTO "Users" ("UserName","Email","FullName","MembershipTier","VipExpiredAt","CreatedAt")
                VALUES (?, ?, ?, ?, ?, ?) RETURNING "Id"
                """, Integer.class, prefix + key, email, name, tier,
                expiry == null ? null : expiry.atOffset(ZoneOffset.UTC), NOW.atOffset(ZoneOffset.UTC));
        ids.add(id);
        return id;
    }

    private JsonNode search(String keyword, String params) throws Exception {
        var uri = URI.create("http://localhost:" + port + "/api/v1/internal/users?keyword="
                + URLEncoder.encode(keyword, StandardCharsets.UTF_8) + params);
        var response = client.send(HttpRequest.newBuilder(uri).header(KEY_HEADER, ADMIN_KEY).timeout(Duration.ofSeconds(15)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        var body = mapper.readTree(response.body());
        assertThat(body.path("messageCode").asText()).isEqualTo("USER_LIST_SUCCESS");
        return body.path("data");
    }
}
