package com.library.userservice.internal.persistence;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountDeletionRepository {
    private final JdbcTemplate jdbc;

    public AccountDeletionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record Balances(long available, long held) {}

    public Optional<Balances> lockWallet(int id) {
        return jdbc.query("""
                SELECT "AvailableBalance", "HeldBalance" FROM "Wallets" WHERE "UserId" = ? FOR UPDATE
                """, (row, index) -> new Balances(row.getLong(1), row.getLong(2)), id).stream().findFirst();
    }

    // IPN khóa đơn trước user/ví. Chỉ đọc trạng thái đã commit để tránh đảo thứ tự khóa.
    public boolean hasPendingPayment(int id) {
        return jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM "WalletTopUps" WHERE "UserId" = ? AND "Status" = 'PENDING')
                    OR EXISTS (SELECT 1 FROM "MembershipPurchases" WHERE "UserId" = ? AND "Status" = 'PENDING')
                """, Boolean.class, id, id);
    }
}
