package com.library.userservice.membership;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class MembershipPurchaseRepository {
    private static final RowMapper<Purchase> ROW = (row, index) -> {
        var appliedAt = row.getTimestamp("AppliedAt");
        return new Purchase(row.getObject("Id", UUID.class), row.getInt("UserId"), row.getString("PackageId"),
                row.getLong("Price"), row.getInt("DurationDays"), row.getString("Status"), row.getString("PaymentSource"),
                row.getString("PaymentTransactionId"), row.getTimestamp("CreatedAt").toInstant(),
                row.getTimestamp("ExpiresAt").toInstant(), row.getString("PaymentUrl"),
                appliedAt == null ? null : appliedAt.toInstant());
    };

    private final JdbcTemplate jdbc;

    public MembershipPurchaseRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Purchase> findByKey(int userId, UUID key) {
        return jdbc.query("""
                SELECT * FROM "MembershipPurchases" WHERE "UserId" = ? AND "IdempotencyKey" = ?
                """, ROW, userId, key).stream().findFirst();
    }

    public Optional<Purchase> findOwned(int userId, UUID id) {
        return jdbc.query("""
                SELECT * FROM "MembershipPurchases" WHERE "UserId" = ? AND "Id" = ?
                """, ROW, userId, id).stream().findFirst();
    }

    public Purchase insert(UUID id, int userId, String packageId, long price, int days, UUID key, String source,
            Instant createdAt, Instant expiresAt, String url) {
        return jdbc.queryForObject("""
                INSERT INTO "MembershipPurchases"
                    ("Id", "UserId", "PackageId", "Price", "DurationDays", "IdempotencyKey",
                     "PaymentSource", "CreatedAt", "ExpiresAt", "PaymentUrl")
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING *
                """, ROW, id, userId, packageId, price, days, key, source,
                Timestamp.from(createdAt), Timestamp.from(expiresAt), url);
    }

    public Optional<Purchase> lock(UUID id) {
        return jdbc.query("""
                SELECT * FROM "MembershipPurchases" WHERE "Id" = ? FOR UPDATE
                """, ROW, id).stream().findFirst();
    }

    public void apply(UUID id, String transaction, Instant at) {
        jdbc.update("""
                UPDATE "MembershipPurchases" SET "Status" = 'SUCCEEDED', "PaymentTransactionId" = ?, "AppliedAt" = ?
                WHERE "Id" = ?
                """, transaction, Timestamp.from(at), id);
    }

    public void finish(UUID id, String status) {
        jdbc.update("""
                UPDATE "MembershipPurchases" SET "Status" = ? WHERE "Id" = ? AND "Status" = 'PENDING'
                """, status, id);
    }

    public int expire(Instant now) {
        return jdbc.update("""
                WITH due AS (
                    SELECT "Id" FROM "MembershipPurchases" WHERE "Status" = 'PENDING' AND "ExpiresAt" <= ?
                    ORDER BY "ExpiresAt", "Id" LIMIT 100 FOR UPDATE SKIP LOCKED
                )
                UPDATE "MembershipPurchases" p SET "Status" = 'EXPIRED' FROM due WHERE p."Id" = due."Id"
                """, Timestamp.from(now));
    }

    public record Purchase(UUID id, int userId, String packageId, long price, int durationDays, String status,
            String source, String transaction, Instant createdAt, Instant expiresAt, String paymentUrl, Instant appliedAt) {
        @Override public String toString() {
            return "Purchase[id=" + id + ", status=" + status + ", paymentUrl=REDACTED]";
        }
    }
}
