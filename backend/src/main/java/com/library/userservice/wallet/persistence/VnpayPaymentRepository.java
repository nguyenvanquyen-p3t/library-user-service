package com.library.userservice.wallet.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Repository;

@Repository
public class VnpayPaymentRepository {
    private final JdbcTemplate jdbc;

    public VnpayPaymentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void lock(String source, String transaction) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))",
                (ResultSetExtractor<Void>) result -> null, "library-user-service:wallet:" + source + ":" + transaction);
    }

    public boolean usedForMembership(String source, String transaction) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM "MembershipPurchases"
                    WHERE "PaymentSource" = ? AND "PaymentTransactionId" = ?)
                """, Boolean.class, source, transaction));
    }

    public boolean usedForTopUp(String source, String transaction) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM "WalletTopUps"
                    WHERE "PaymentSource" = ? AND "PaymentTransactionId" = ?)
                    OR EXISTS (SELECT 1 FROM "WalletTransactions" WHERE "Source" = ? AND "OperationKey" = ?)
                """, Boolean.class, source, transaction, source, transaction));
    }
}
