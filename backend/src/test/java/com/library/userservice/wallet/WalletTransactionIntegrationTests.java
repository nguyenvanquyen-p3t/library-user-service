package com.library.userservice.wallet;

import com.library.userservice.security.UserAccessTokenService;
import com.library.userservice.security.UserSecurityTestKeys;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "debug=false")
@Transactional // Dùng rollback để dọn fixture vì WalletTransactions là append-only.
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class WalletTransactionIntegrationTests extends UserSecurityTestKeys {
    private static final String PATH = "/api/v1/users/me/wallet/transactions";

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserAccessTokenService jwt;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void listsOnlyCallerWalletWithStableOrderAcrossPages() throws Exception {
        var caller = fixture(true);
        var other = fixture(true);
        var sameTime = OffsetDateTime.parse("2026-11-29T16:00:00+07:00");
        long topUpId = insertTopUp(caller, Long.MAX_VALUE, sameTime);
        long holdId = insertHold(caller, sameTime);
        long olderId = insertTopUp(caller, 100, sameTime.minusMinutes(1));
        insertTopUp(other, 999, sameTime.plusMinutes(1));

        mvc.perform(get(PATH).header("Authorization", caller.authorization())
                        .param("userId", Integer.toString(other.userId())).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.messageCode").value("WALLET_TRANSACTION_LIST_SUCCESS"))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(1))
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(is(holdId), Long.class))
                .andExpect(jsonPath("$.data.items[0].type").value("HOLD"))
                .andExpect(jsonPath("$.data.items[0].availableDelta").value("-50000"))
                .andExpect(jsonPath("$.data.items[0].heldDelta").value("50000"))
                .andExpect(jsonPath("$.data.items[0].createdAt").value("2026-11-29T09:00:00Z"));

        mvc.perform(get(PATH).header("Authorization", caller.authorization()).param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.items[0].id").value(is(topUpId), Long.class))
                .andExpect(jsonPath("$.data.items[0].type").value("TOPUP"))
                .andExpect(jsonPath("$.data.items[0].availableDelta").value(Long.toString(Long.MAX_VALUE)))
                .andExpect(jsonPath("$.data.items[0].heldDelta").value("0"));

        mvc.perform(get(PATH).header("Authorization", caller.authorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.items.length()").value(3))
                .andExpect(jsonPath("$.data.items[2].id").value(is(olderId), Long.class));

        mvc.perform(get(PATH).header("Authorization", other.authorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].availableDelta").value("999"));
    }

    @Test
    void acceptsEmptyWalletAndOutOfRangePages() throws Exception {
        var caller = fixture(true);
        mvc.perform(get(PATH).header("Authorization", caller.authorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        insertTopUp(caller, 100, OffsetDateTime.parse("2026-11-29T09:00:00Z"));
        mvc.perform(get(PATH).header("Authorization", caller.authorization())
                        .param("page", "2147483647").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.page").value(Integer.MAX_VALUE))
                .andExpect(jsonPath("$.data.size").value(100));
    }

    @Test
    void rejectsAccountWithoutWallet() throws Exception {
        var caller = fixture(false);
        mvc.perform(get(PATH).header("Authorization", caller.authorization()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.messageCode").value("ACCESS_DENIED"));
    }

    @Test
    void requiresValidBearerAndSession() throws Exception {
        mvc.perform(get(PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.messageCode").value("AUTHENTICATION_REQUIRED"));
        mvc.perform(get(PATH).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.messageCode").value("ACCESS_TOKEN_INVALID"));

        var caller = fixture(true);
        jdbc.update("""
                UPDATE "UserSessions" SET "RevokedAt" = CURRENT_TIMESTAMP, "RevocationReason" = 'LOGOUT'
                WHERE "Id" = ?
                """, caller.sid());
        mvc.perform(get(PATH).header("Authorization", caller.authorization()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.messageCode").value("SESSION_INACTIVE"));
    }

    @ParameterizedTest
    @CsvSource({"page, abc, TYPE_MISMATCH", "page, 2147483648, TYPE_MISMATCH", "page, -1, OUT_OF_RANGE",
            "size, 0, OUT_OF_RANGE", "size, 101, OUT_OF_RANGE"})
    void validatesPagination(String parameter, String value, String error) throws Exception {
        var caller = fixture(true);
        mvc.perform(get(PATH).header("Authorization", caller.authorization()).param(parameter, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.messageCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.data.errors[0].field").value(parameter))
                .andExpect(jsonPath("$.data.errors[0].code").value(error));
    }

    private Fixture fixture(boolean hasWallet) {
        String name = "wallet-test-" + UUID.randomUUID();
        int userId = jdbc.queryForObject("""
                INSERT INTO "Users" ("UserName", "Email", "FullName") VALUES (?, ?, 'Wallet Test') RETURNING "Id"
                """, Integer.class, name, name + "@example.com");
        if (hasWallet) jdbc.update("INSERT INTO \"Wallets\" (\"UserId\") VALUES (?)", userId);
        var sid = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO "UserSessions" ("Id", "UserId", "ExpiresAt")
                VALUES (?, ?, CURRENT_TIMESTAMP + INTERVAL '30 days')
                """, sid, userId);
        return new Fixture(userId, sid, "Bearer " + jwt.issue(userId, sid));
    }

    private long insertTopUp(Fixture wallet, long amount, OffsetDateTime createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO "WalletTransactions"
                    ("UserId", "Type", "AvailableDelta", "HeldDelta", "Source", "OperationKey", "CreatedAt")
                VALUES (?, 'TOPUP', ?, 0, 'wallet-test', ?, ?) RETURNING "Id"
                """, Long.class, wallet.userId(), amount, UUID.randomUUID().toString(), createdAt);
    }

    private long insertHold(Fixture wallet, OffsetDateTime createdAt) {
        long depositHoldId = jdbc.queryForObject("""
                INSERT INTO "DepositHolds" ("UserId", "BorrowReference", "OriginalAmount", "RemainingAmount")
                VALUES (?, ?, 50000, 50000) RETURNING "Id"
                """, Long.class, wallet.userId(), UUID.randomUUID().toString());
        return jdbc.queryForObject("""
                INSERT INTO "WalletTransactions"
                    ("UserId", "DepositHoldId", "Type", "AvailableDelta", "HeldDelta", "Source", "OperationKey", "CreatedAt")
                VALUES (?, ?, 'HOLD', -50000, 50000, 'wallet-test', ?, ?) RETURNING "Id"
                """, Long.class, wallet.userId(), depositHoldId, UUID.randomUUID().toString(), createdAt);
    }

    private record Fixture(int userId, UUID sid, String authorization) {}
}
