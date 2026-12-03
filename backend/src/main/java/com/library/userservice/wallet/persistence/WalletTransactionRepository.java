package com.library.userservice.wallet.persistence;

import com.library.userservice.wallet.dto.WalletTransactionPage.Item;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WalletTransactionRepository {
    private final JdbcTemplate jdbc;

    public WalletTransactionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean walletExists(int userId) {
        return jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM "Wallets" WHERE "UserId" = ?)
                """, Boolean.class, userId);
    }

    public long countByUserId(int userId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM "WalletTransactions" WHERE "UserId" = ?
                """, Long.class, userId);
    }

    public List<Item> findPageByUserId(int userId, int size, long offset) {
        return jdbc.query("""
                SELECT "Id", "Type", "AvailableDelta", "HeldDelta", "CreatedAt"
                FROM "WalletTransactions"
                WHERE "UserId" = ?
                ORDER BY "CreatedAt" DESC, "Id" DESC
                LIMIT ? OFFSET ?
                """, (row, index) -> new Item(row.getLong("Id"), row.getString("Type"),
                        Long.toString(row.getLong("AvailableDelta")), Long.toString(row.getLong("HeldDelta")),
                        row.getObject("CreatedAt", OffsetDateTime.class).toInstant()), userId, size, offset);
    }
}
