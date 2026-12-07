package com.library.userservice.wallet;

import com.library.userservice.security.UserSecurityTestKeys;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Mỗi ca dùng schema riêng trên UserDB_test, không đổi schema của ứng dụng. */
@SpringBootTest(properties = "debug=false")
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class WalletTopUpMigrationTests extends UserSecurityTestKeys {
    private static final Instant CREATED = Instant.parse("2026-12-06T03:00:00Z");
    private static final Timestamp EXPIRES = Timestamp.from(CREATED.plusSeconds(900));
    private static final String PAYMENT_URL = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?demo=placeholder";
    @Autowired DataSource dataSource;
    private String schema;
    private String originalSchema;
    private Connection connection;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareVersionNine() throws SQLException {
        schema = "v10_test_" + UUID.randomUUID().toString().replace("-", "");
        migration("9").migrate();
        connection = dataSource.getConnection();
        originalSchema = connection.getSchema();
        connection.setSchema(schema);
        jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
    }

    @AfterEach
    void removeTestSchema() throws SQLException {
        try {
            if (connection != null) {
                try { connection.setSchema(originalSchema); }
                finally { connection.close(); }
            }
        } finally {
            if (schema != null) new JdbcTemplate(dataSource).execute("DROP SCHEMA IF EXISTS \"" + schema + "\" CASCADE");
        }
    }

    @Test
    void upgradesWithBusinessDataAndEnforcesTopUpIntegrity() {
        int userId = seedBusinessData();
        var before = snapshot();
        assertThat(migration("10").migrate().migrationsExecuted).isEqualTo(1);
        assertThat(snapshot()).isEqualTo(before);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = ? AND table_type = 'BASE TABLE' AND table_name <> 'flyway_schema_history'
                """, Integer.class, schema)).isEqualTo(12);
        assertThat(jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = ? AND table_name = 'WalletTopUps'
                  AND column_name IN ('IdempotencyKey', 'ExpiresAt', 'PaymentUrl')
                  AND is_nullable = 'NO' AND column_default IS NULL
                """, String.class, schema)).containsExactlyInAnyOrder("IdempotencyKey", "ExpiresAt", "PaymentUrl");
        assertThat(jdbc.queryForObject("""
                SELECT indexdef FROM pg_indexes WHERE schemaname = ? AND indexname = 'IDX_WalletTopUps_Pending_ExpiresAt'
                """, String.class, schema)).contains("\"ExpiresAt\", \"Id\"", "WHERE", "PENDING");

        UUID key = UUID.randomUUID();
        insertTopUp(userId, key, EXPIRES, PAYMENT_URL, "PENDING", null, null);
        rejects("23505", () -> insertTopUp(userId, key, EXPIRES, PAYMENT_URL, "PENDING", null, null));
        insertTopUp(user(), key, EXPIRES, PAYMENT_URL, "PENDING", null, null);
        rejects("23502", () -> insertTopUp(userId, null, EXPIRES, PAYMENT_URL, "PENDING", null, null));
        rejects("23502", () -> insertTopUp(userId, UUID.randomUUID(), null, PAYMENT_URL, "PENDING", null, null));
        rejects("23502", () -> insertTopUp(userId, UUID.randomUUID(), EXPIRES, null, "PENDING", null, null));
        for (String url : List.of("", " \t\n")) {
            rejects("23514", () -> insertTopUp(userId, UUID.randomUUID(), EXPIRES, url, "PENDING", null, null));
        }
        for (int seconds : List.of(0, -1)) {
            rejects("23514", () -> insertTopUp(userId, UUID.randomUUID(), Timestamp.from(CREATED.plusSeconds(seconds)),
                    PAYMENT_URL, "PENDING", null, null));
        }
        for (String status : List.of("FAILED", "CANCELLED", "EXPIRED")) {
            insertTopUp(userId, UUID.randomUUID(), EXPIRES, PAYMENT_URL, status, null, null);
        }
        rejects("23514", () -> insertTopUp(userId, UUID.randomUUID(), EXPIRES, PAYMENT_URL, "UNKNOWN", null, null));
        rejects("23514", () -> insertTopUp(userId, UUID.randomUUID(), EXPIRES, PAYMENT_URL, "SUCCEEDED", null, null));

        String payment = UUID.randomUUID().toString();
        recordTopUp(userId, payment);
        Timestamp credited = Timestamp.from(CREATED.plusSeconds(1200));
        insertTopUp(userId, UUID.randomUUID(), EXPIRES, PAYMENT_URL, "SUCCEEDED", payment, credited);
        rejects("23514", () -> insertTopUp(userId, UUID.randomUUID(), EXPIRES, PAYMENT_URL, "FAILED", payment, credited));
        rejects("23505", () -> insertTopUp(userId, UUID.randomUUID(), EXPIRES, PAYMENT_URL, "SUCCEEDED", payment, credited));
        rejects("23503", () -> insertTopUp(userId, UUID.randomUUID(), EXPIRES, PAYMENT_URL, "SUCCEEDED", "missing", credited));
        rejects("23503", () -> insertTopUp(Integer.MAX_VALUE, UUID.randomUUID(), EXPIRES, PAYMENT_URL, "PENDING", null, null));
        rejects("23514", () -> jdbc.update("UPDATE \"WalletTransactions\" SET \"AvailableDelta\" = 1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "SUCCEEDED"})
    void rejectsExistingRequestsWithoutChangingVersionNine(String status) {
        int userId = seedBusinessData();
        String payment = "SUCCEEDED".equals(status) ? UUID.randomUUID().toString() : null;
        if (payment != null) recordTopUp(userId, payment);
        jdbc.update("""
                INSERT INTO "WalletTopUps" ("Id", "UserId", "Amount", "Status", "PaymentSource",
                    "PaymentTransactionId", "CreatedAt", "CreditedAt") VALUES (?, ?, 10000, ?, 'TEST', ?, ?, ?)
                """, UUID.randomUUID(), userId, status, payment, Timestamp.from(CREATED),
                payment == null ? null : Timestamp.from(CREATED.plusSeconds(60)));
        var before = snapshot();
        var oldRequests = jdbc.queryForList("SELECT row_to_json(t)::text FROM \"WalletTopUps\" t", String.class);
        assertThatThrownBy(() -> migration("10").migrate()).isInstanceOf(FlywayException.class)
                .hasStackTraceContaining("V10 requires an empty WalletTopUps table");
        assertThat(snapshot()).isEqualTo(before);
        assertThat(jdbc.queryForList("SELECT row_to_json(t)::text FROM \"WalletTopUps\" t", String.class)).isEqualTo(oldRequests);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.columns
                WHERE table_schema = ? AND table_name = 'WalletTopUps'
                  AND column_name IN ('IdempotencyKey', 'ExpiresAt', 'PaymentUrl')
                """, Integer.class, schema)).isZero();
        assertThat(jdbc.queryForObject("SELECT max(version::int) FROM flyway_schema_history", Integer.class)).isEqualTo(9);
        rejects("23514", () -> jdbc.update("UPDATE \"WalletTopUps\" SET \"Status\" = 'FAILED'"));
    }

    private Flyway migration(String target) {
        return Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                .locations("classpath:db/migration").target(target).load();
    }

    private int user() {
        String name = "v10_" + UUID.randomUUID().toString().replace("-", "");
        int id = jdbc.queryForObject("""
                INSERT INTO "Users" ("UserName", "Email", "FullName") VALUES (?, ?, 'V10 test') RETURNING "Id"
                """, Integer.class, name, name + "@example.com");
        jdbc.update("INSERT INTO \"UserRoles\" (\"UserId\", \"RoleId\") SELECT ?, \"Id\" FROM \"Roles\" WHERE \"Name\" = 'READER'", id);
        return id;
    }

    private int seedBusinessData() {
        int id = user();
        jdbc.update("UPDATE \"Wallets\" SET \"AvailableBalance\" = 7000, \"HeldBalance\" = 3000 WHERE \"UserId\" = ?", id);
        recordTopUp(id, "seed");
        long hold = jdbc.queryForObject("""
                INSERT INTO "DepositHolds" ("UserId", "BorrowReference", "OriginalAmount", "RemainingAmount")
                VALUES (?, 'seed-borrow', 3000, 3000) RETURNING "Id"
                """, Long.class, id);
        jdbc.update("""
                INSERT INTO "WalletTransactions" ("UserId", "DepositHoldId", "Type", "AvailableDelta", "HeldDelta", "Source", "OperationKey")
                VALUES (?, ?, 'HOLD', -3000, 3000, 'BORROW', 'seed-hold')
                """, id, hold);
        UUID session = UUID.randomUUID();
        jdbc.update("INSERT INTO \"UserSessions\" (\"Id\", \"UserId\", \"ExpiresAt\") VALUES (?, ?, CURRENT_TIMESTAMP + INTERVAL '1 day')", session, id);
        jdbc.update("""
                INSERT INTO "RefreshTokens" ("UserId", "SessionId", "TokenHash", "ExpiresAt")
                VALUES (?, ?, 'v10-test-fixture-not-a-real-token', CURRENT_TIMESTAMP + INTERVAL '1 hour')
                """, id, session);
        jdbc.update("""
                INSERT INTO "MembershipPurchases" ("Id", "UserId", "PackageId", "Price", "DurationDays", "PaymentSource")
                VALUES (?, ?, 'test-package', 50000, 30, 'TEST')
                """, UUID.randomUUID(), id);
        return id;
    }

    private void recordTopUp(int userId, String payment) {
        jdbc.update("""
                INSERT INTO "WalletTransactions" ("UserId", "Type", "AvailableDelta", "HeldDelta", "Source", "OperationKey")
                VALUES (?, 'TOPUP', 10000, 0, 'TEST', ?)
                """, userId, payment);
    }

    private void insertTopUp(int userId, UUID key, Timestamp expires, String url, String status, String payment, Timestamp credited) {
        jdbc.update("""
                INSERT INTO "WalletTopUps" ("Id", "UserId", "Amount", "Status", "PaymentSource", "CreatedAt",
                    "IdempotencyKey", "ExpiresAt", "PaymentUrl", "PaymentTransactionId", "CreditedAt")
                VALUES (?, ?, 10000, ?, 'TEST', ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), userId, status, Timestamp.from(CREATED), key, expires, url, payment, credited);
    }

    private Map<String, List<String>> snapshot() {
        var result = new LinkedHashMap<String, List<String>>();
        for (String table : List.of("Users", "Roles", "UserRoles", "UserIdentities", "Wallets", "DepositHolds",
                "WalletTransactions", "UserSessions", "RefreshTokens", "VerificationCodes", "MembershipPurchases")) {
            result.put(table, jdbc.queryForList("SELECT row_to_json(t)::text FROM \"" + table + "\" t ORDER BY 1", String.class));
        }
        return result;
    }

    private void rejects(String state, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(DataIntegrityViolationException.class).satisfies(exception ->
                assertThat(((DataIntegrityViolationException) exception).getMostSpecificCause())
                        .isInstanceOfSatisfying(SQLException.class, cause -> assertThat(cause.getSQLState()).isEqualTo(state)));
    }
}
