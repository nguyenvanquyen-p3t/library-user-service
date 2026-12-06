package com.library.userservice.user.persistence;

import com.library.userservice.internal.dto.MembershipUpdateResult;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserMembershipRepository {
    private final JdbcTemplate jdbc;
    public UserMembershipRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Caller đã khóa user; không save entity JPA mang hai cột hội viên chỉ đọc. */
    public MembershipUpdateResult update(int id, String tier, Instant expiry) {
        return jdbc.queryForObject("""
                UPDATE "Users" SET "MembershipTier" = ?, "VipExpiredAt" = ? WHERE "Id" = ?
                RETURNING "MembershipTier", "VipExpiredAt"
                """, (row, index) -> {
                    var storedExpiry = row.getObject("VipExpiredAt", OffsetDateTime.class);
                    return new MembershipUpdateResult(id, row.getString("MembershipTier"),
                            storedExpiry == null ? null : storedExpiry.toInstant());
                }, tier, expiry == null ? null : expiry.atOffset(ZoneOffset.UTC), id);
    }
}
