package com.library.userservice.internal;

import com.library.userservice.security.UserSecurityTestKeys;
import com.library.userservice.user.persistence.ProfileWalletRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** HTTP/JDBC và transaction đọc thật, chỉ dùng UserDB_test và khóa RSA tạm. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "debug=false")
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class InternalUserWalletIntegrationTests extends UserSecurityTestKeys {
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper mapper;
    @MockitoSpyBean ProfileWalletRepository wallets;
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final List<Integer> fixtureIds = new ArrayList<>();

    @AfterEach void cleanup() {
        reset(wallets);
        for (int id : fixtureIds) jdbc.update("DELETE FROM \"Users\" WHERE \"Id\" = ?", id);
    }

    @Test void readsZeroAndBigintBalancesOfTheRequestedUserWithoutWriting() throws Exception {
        int first = fixture(true);
        int second = fixture(true);
        jdbc.update("UPDATE \"Wallets\" SET \"AvailableBalance\" = ? WHERE \"UserId\" = ?", Long.MAX_VALUE, second);
        var beforeFirst = snapshot(first);
        var beforeSecond = snapshot(second);
        assertBalances(first, "0", "0");
        assertBalances(second, "9223372036854775807", "0");
        assertThat(snapshot(first)).isEqualTo(beforeFirst);
        assertThat(snapshot(second)).isEqualTo(beforeSecond);
    }

    @Test void readsHeldBalanceAndBannedUserWithoutChangingTheWallet() throws Exception {
        int id = fixture(true);
        jdbc.update("UPDATE \"Users\" SET \"Status\" = 'BANNED' WHERE \"Id\" = ?", id);
        jdbc.update("UPDATE \"Wallets\" SET \"AvailableBalance\" = 65000, \"HeldBalance\" = 50000 WHERE \"UserId\" = ?", id);
        jdbc.update("""
                INSERT INTO "DepositHolds" ("UserId", "BorrowReference", "OriginalAmount", "RemainingAmount")
                VALUES (?, ?, 50000, 50000)
                """, id, "admin-wallet-" + UUID.randomUUID());
        try {
            var before = snapshot(id);
            var holds = jdbc.queryForList("SELECT * FROM \"DepositHolds\" WHERE \"UserId\" = ?", id);
            assertBalances(id, "65000", "50000");
            assertThat(snapshot(id)).isEqualTo(before);
            assertThat(jdbc.queryForList("SELECT * FROM \"DepositHolds\" WHERE \"UserId\" = ?", id)).isEqualTo(holds);
        } finally {
            jdbc.update("DELETE FROM \"DepositHolds\" WHERE \"UserId\" = ?", id);
        }
    }

    @Test void distinguishesMissingUserAndMissingWallet() throws Exception {
        int id = fixture(false);
        assertCode(get(id), 404, "WALLET_NOT_FOUND");
        jdbc.update("DELETE FROM \"Users\" WHERE \"Id\" = ?", id);
        assertCode(get(id), 404, "USER_NOT_FOUND");
    }

    @Test void readsInsideARealReadOnlyReadCommittedTransaction() throws Exception {
        int id = fixture(true);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            assertThat(TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
            assertThat(jdbc.queryForObject("SHOW transaction_read_only", String.class)).isEqualTo("on");
            assertThat(jdbc.queryForObject("SHOW transaction_isolation", String.class)).isEqualTo("read committed");
            return invocation.callRealMethod();
        }).when(wallets).findByUserId(id);
        assertBalances(id, "0", "0");
    }

    private int fixture(boolean reader) {
        String name = "admin-wallet-" + UUID.randomUUID();
        int id = jdbc.queryForObject("INSERT INTO \"Users\" (\"UserName\", \"Email\", \"FullName\") VALUES (?, ?, ?) RETURNING \"Id\"",
                Integer.class, name, name + "@example.com", "Nguyễn Văn A");
        fixtureIds.add(id);
        if (reader) jdbc.update("INSERT INTO \"UserRoles\" SELECT ?, \"Id\" FROM \"Roles\" WHERE \"Name\" = 'READER'", id);
        return id;
    }

    private List<Object> snapshot(int id) {
        return List.of(jdbc.queryForMap("SELECT * FROM \"Users\" WHERE \"Id\" = ?", id),
                jdbc.queryForList("SELECT * FROM \"Wallets\" WHERE \"UserId\" = ?", id),
                jdbc.queryForList("SELECT * FROM \"UserSessions\" WHERE \"UserId\" = ?", id),
                jdbc.queryForList("SELECT * FROM \"RefreshTokens\" WHERE \"UserId\" = ?", id),
                jdbc.queryForList("SELECT * FROM \"WalletTransactions\" WHERE \"UserId\" = ?", id));
    }

    private HttpResponse<String> get(int id) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/internal/users/" + id + "/wallet")).header(KEY_HEADER, BORROW_KEY)
                .timeout(java.time.Duration.ofSeconds(15)).header("Accept", "application/json").GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private void assertBalances(int id, String available, String held) throws Exception {
        var response = get(id);
        assertCode(response, 200, "WALLET_GET_SUCCESS");
        var data = mapper.readTree(response.body()).path("data");
        assertThat(data.size()).isEqualTo(2);
        assertThat(data.path("availableBalance").toString()).isEqualTo("\"" + available + "\"");
        assertThat(data.path("heldBalance").toString()).isEqualTo("\"" + held + "\"");
    }

    private void assertCode(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        var body = mapper.readTree(response.body());
        assertThat(body.path("messageCode").asText()).isEqualTo(code);
        if (status == 404) assertThat(body.path("data").isNull()).isTrue();
    }
}
