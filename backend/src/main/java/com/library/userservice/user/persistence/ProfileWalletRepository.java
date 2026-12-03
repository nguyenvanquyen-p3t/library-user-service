package com.library.userservice.user.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProfileWalletRepository {
    private final JdbcTemplate jdbc;

    public ProfileWalletRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<ProfileWallet> findByUserId(int userId) {
        return DataAccessUtils.optionalResult(jdbc.query("""
                SELECT u."MembershipTier", u."VipExpiredAt", w."AvailableBalance", w."HeldBalance"
                FROM "Users" u
                LEFT JOIN "Wallets" w ON w."UserId" = u."Id"
                WHERE u."Id" = ?
                """, (row, index) -> {
                    var expiry = row.getObject("VipExpiredAt", OffsetDateTime.class);
                    return new ProfileWallet(row.getString("MembershipTier"), expiry == null ? null : expiry.toInstant(),
                            row.getObject("AvailableBalance", Long.class), row.getObject("HeldBalance", Long.class));
                }, userId));
    }

    public record ProfileWallet(String membershipTier, Instant vipExpiredAt, Long availableBalance, Long heldBalance) {}
}
