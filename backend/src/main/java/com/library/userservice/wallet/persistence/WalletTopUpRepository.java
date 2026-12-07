package com.library.userservice.wallet.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class WalletTopUpRepository {
    private final JdbcTemplate jdbc;
    private static final RowMapper<TopUp> ROW = (row, index) -> new TopUp(row.getObject("Id", UUID.class),
            row.getInt("UserId"), row.getLong("Amount"), row.getString("Status"), row.getString("PaymentSource"),
            row.getString("PaymentTransactionId"), row.getTimestamp("CreatedAt").toInstant(),
            row.getTimestamp("ExpiresAt").toInstant(), row.getString("PaymentUrl"),
            row.getTimestamp("CreditedAt") == null ? null : row.getTimestamp("CreditedAt").toInstant());

    public WalletTopUpRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public boolean walletExists(int userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM \"Wallets\" WHERE \"UserId\" = ?)", Boolean.class, userId));
    }

    public Optional<TopUp> findByKey(int userId, UUID key) {
        return jdbc.query("SELECT * FROM \"WalletTopUps\" WHERE \"UserId\" = ? AND \"IdempotencyKey\" = ?", ROW, userId, key).stream().findFirst();
    }

    public Optional<TopUp> findOwned(int userId, UUID id) {
        return jdbc.query("SELECT * FROM \"WalletTopUps\" WHERE \"UserId\" = ? AND \"Id\" = ?", ROW, userId, id).stream().findFirst();
    }

    public TopUp insert(UUID id, int userId, long amount, UUID key, String source, Instant created, Instant expires, String url) {
        return jdbc.queryForObject("""
                INSERT INTO "WalletTopUps" ("Id", "UserId", "Amount", "IdempotencyKey", "PaymentSource", "CreatedAt", "ExpiresAt", "PaymentUrl")
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING *
                """, ROW, id, userId, amount, key, source, Timestamp.from(created), Timestamp.from(expires), url);
    }

    public void lockOperation(String source, String transaction) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", (ResultSetExtractor<Void>) result -> null,
                "library-user-service:wallet:" + source + ":" + transaction);
    }

    public Optional<TopUp> lockTopUp(UUID id) {
        return jdbc.query("SELECT * FROM \"WalletTopUps\" WHERE \"Id\" = ? FOR UPDATE", ROW, id).stream().findFirst();
    }

    public Optional<Ledger> findPayment(String source, String transaction) {
        return jdbc.query("""
                SELECT "UserId", "Type", "AvailableDelta", "HeldDelta", "DepositHoldId" FROM "WalletTransactions"
                WHERE "Source" = ? AND "OperationKey" = ?
                """, (row, index) -> new Ledger(row.getInt("UserId"), row.getString("Type"), row.getLong("AvailableDelta"),
                row.getLong("HeldDelta"), row.getObject("DepositHoldId") == null), source, transaction).stream().findFirst();
    }

    public Optional<Long> lockWallet(int userId) {
        return jdbc.query("SELECT \"AvailableBalance\" FROM \"Wallets\" WHERE \"UserId\" = ? FOR UPDATE",
                (row, index) -> row.getLong(1), userId).stream().findFirst();
    }

    public void credit(TopUp topUp, String transaction, Instant at) {
        jdbc.update("UPDATE \"Wallets\" SET \"AvailableBalance\" = \"AvailableBalance\" + ?, \"UpdatedAt\" = ? WHERE \"UserId\" = ?",
                topUp.amount(), Timestamp.from(at), topUp.userId());
        jdbc.update("""
                INSERT INTO "WalletTransactions" ("UserId", "Type", "AvailableDelta", "HeldDelta", "Source", "OperationKey", "CreatedAt")
                VALUES (?, 'TOPUP', ?, 0, ?, ?, ?)
                """, topUp.userId(), topUp.amount(), topUp.source(), transaction, Timestamp.from(at));
        jdbc.update("""
                UPDATE "WalletTopUps" SET "Status" = 'SUCCEEDED', "PaymentTransactionId" = ?, "CreditedAt" = ? WHERE "Id" = ?
                """, transaction, Timestamp.from(at), topUp.id());
    }

    public void finish(UUID id, String status) {
        jdbc.update("UPDATE \"WalletTopUps\" SET \"Status\" = ? WHERE \"Id\" = ? AND \"Status\" = 'PENDING'", status, id);
    }

    public int expire(Instant now) {
        return jdbc.update("""
                WITH due AS (
                    SELECT "Id" FROM "WalletTopUps" WHERE "Status" = 'PENDING' AND "ExpiresAt" <= ?
                    ORDER BY "ExpiresAt", "Id" LIMIT 100 FOR UPDATE SKIP LOCKED
                )
                UPDATE "WalletTopUps" t SET "Status" = 'EXPIRED' FROM due WHERE t."Id" = due."Id"
                """, Timestamp.from(now));
    }

    public record TopUp(UUID id, int userId, long amount, String status, String source, String transaction,
            Instant createdAt, Instant expiresAt, String paymentUrl, Instant creditedAt) {
        @Override public String toString() { return "TopUp[id=" + id + ", status=" + status + ", paymentUrl=REDACTED]"; }
    }
    public record Ledger(int userId, String type, long availableDelta, long heldDelta, boolean noDeposit) {
        public boolean matches(TopUp topUp) {
            return userId == topUp.userId() && "TOPUP".equals(type) && availableDelta == topUp.amount() && heldDelta == 0 && noDeposit;
        }
    }
}
