package com.library.userservice.wallet.persistence;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Repository;

@Repository
public class WalletDepositRepository {
    private static final String BORROW_SOURCE = "BORROW";
    private final JdbcTemplate jdbc;

    public WalletDepositRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void lockOperation(String operationKey) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))",
                (ResultSetExtractor<Void>) result -> null,
                "library-user-service:wallet:" + BORROW_SOURCE + ":" + operationKey);
    }

    public Optional<DepositOperation> findOperation(String operationKey) {
        return jdbc.query("""
                SELECT t."Id", t."UserId", t."Type", t."AvailableDelta", t."HeldDelta", h."BorrowReference"
                FROM "WalletTransactions" t
                LEFT JOIN "DepositHolds" h ON h."Id" = t."DepositHoldId" AND h."UserId" = t."UserId"
                WHERE t."Source" = ? AND t."OperationKey" = ?
                """, (row, index) -> new DepositOperation(row.getLong("Id"), row.getInt("UserId"),
                        row.getString("Type"), row.getLong("AvailableDelta"), row.getLong("HeldDelta"),
                        row.getString("BorrowReference")), BORROW_SOURCE, operationKey).stream().findFirst();
    }

    public boolean lockDeletedStatus(int userId) {
        return jdbc.query("""
                SELECT "Status" = 'DELETED' FROM "Users" WHERE "Id" = ? FOR SHARE
                """, (ResultSetExtractor<Boolean>) row -> row.next() && row.getBoolean(1), userId);
    }

    public Optional<Long> lockWallet(int userId) {
        return jdbc.query("""
                SELECT "AvailableBalance" FROM "Wallets" WHERE "UserId" = ? FOR UPDATE
                """, (row, index) -> row.getLong("AvailableBalance"), userId).stream().findFirst();
    }

    public Optional<Long> createHold(int userId, String borrowReference, long amount) {
        return jdbc.query("""
                INSERT INTO "DepositHolds" ("UserId", "BorrowReference", "OriginalAmount", "RemainingAmount", "CreatedAt")
                VALUES (?, ?, ?, ?, statement_timestamp())
                ON CONFLICT ("BorrowReference") DO NOTHING
                RETURNING "Id"
                """, (row, index) -> row.getLong("Id"), userId, borrowReference, amount, amount).stream().findFirst();
    }

    public void moveBalanceToHold(int userId, long amount) {
        jdbc.update("""
                UPDATE "Wallets"
                SET "AvailableBalance" = "AvailableBalance" - ?, "HeldBalance" = "HeldBalance" + ?,
                    "UpdatedAt" = statement_timestamp()
                WHERE "UserId" = ?
                """, amount, amount, userId);
    }

    public long recordHold(int userId, long depositHoldId, long amount, String operationKey) {
        return jdbc.queryForObject("""
                INSERT INTO "WalletTransactions"
                    ("UserId", "DepositHoldId", "Type", "AvailableDelta", "HeldDelta", "Source", "OperationKey", "CreatedAt")
                VALUES (?, ?, 'HOLD', ?, ?, ?, ?, statement_timestamp())
                RETURNING "Id"
                """, Long.class, userId, depositHoldId, -amount, amount, BORROW_SOURCE, operationKey);
    }

    public Optional<HeldDeposit> lockHold(int userId, String borrowReference) {
        return jdbc.query("""
                SELECT "Id", "RemainingAmount" FROM "DepositHolds"
                WHERE "UserId" = ? AND "BorrowReference" = ? FOR UPDATE
                """, (row, index) -> new HeldDeposit(row.getLong("Id"), row.getLong("RemainingAmount")),
                userId, borrowReference).stream().findFirst();
    }

    public void moveBalanceToAvailable(int userId, long amount) {
        jdbc.update("""
                UPDATE "Wallets"
                SET "AvailableBalance" = "AvailableBalance" + ?, "HeldBalance" = "HeldBalance" - ?,
                    "UpdatedAt" = statement_timestamp()
                WHERE "UserId" = ?
                """, amount, amount, userId);
    }

    public void closeHold(long depositHoldId) {
        jdbc.update("""
                UPDATE "DepositHolds" SET "RemainingAmount" = 0, "ClosedAt" = statement_timestamp()
                WHERE "Id" = ?
                """, depositHoldId);
    }

    public long recordRelease(int userId, long depositHoldId, long amount, String operationKey) {
        return jdbc.queryForObject("""
                INSERT INTO "WalletTransactions"
                    ("UserId", "DepositHoldId", "Type", "AvailableDelta", "HeldDelta", "Source", "OperationKey", "CreatedAt")
                VALUES (?, ?, 'RELEASE', ?, ?, ?, ?, statement_timestamp())
                RETURNING "Id"
                """, Long.class, userId, depositHoldId, amount, -amount, BORROW_SOURCE, operationKey);
    }

    public void deductHeldBalance(int userId, long amount) {
        jdbc.update("""
                UPDATE "Wallets"
                SET "HeldBalance" = "HeldBalance" - ?, "UpdatedAt" = statement_timestamp()
                WHERE "UserId" = ?
                """, amount, userId);
    }

    public void updateRemainingAmount(long depositHoldId, long remainingAmount) {
        jdbc.update("""
                UPDATE "DepositHolds" SET "RemainingAmount" = ? WHERE "Id" = ?
                """, remainingAmount, depositHoldId);
    }

    public long recordDeduction(int userId, long depositHoldId, long amount, String operationKey) {
        return jdbc.queryForObject("""
                INSERT INTO "WalletTransactions"
                    ("UserId", "DepositHoldId", "Type", "AvailableDelta", "HeldDelta", "Source", "OperationKey", "CreatedAt")
                VALUES (?, ?, 'DEDUCT', 0, ?, ?, ?, statement_timestamp())
                RETURNING "Id"
                """, Long.class, userId, depositHoldId, -amount, BORROW_SOURCE, operationKey);
    }

    public record HeldDeposit(long id, long remainingAmount) {}

    public record DepositOperation(long id, int userId, String type, long availableDelta, long heldDelta,
                                   String borrowReference) {}
}
