package com.library.userservice.user.persistence;

import com.library.userservice.internal.dto.InternalUserPage.Item;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InternalUserListRepository {
    // NFD tách dấu thanh và dấu nguyên âm. Đ/đ không tách được bằng NFD.
    private static final String FOLD = "lower(translate(normalize(%s, NFD), "
            + "'Đđ\u0300\u0301\u0303\u0309\u0323\u0302\u0306\u031B', 'dd'))";

    private static final String FILTER = """
            FROM (
                SELECT "Id", "UserName", "Email", "FullName", "Status", "VipExpiredAt", "CreatedAt",
                       CASE WHEN "MembershipTier" = 'VIP' AND "VipExpiredAt" > ?
                            THEN 'VIP' ELSE 'FREE' END AS tier
                FROM "Users" WHERE "Status" <> 'DELETED'
            ) u
            CROSS JOIN (SELECT %s AS term, ?::text AS requested_tier) f
            WHERE (f.requested_tier IS NULL OR u.tier = f.requested_tier)
              AND (f.term IS NULL OR strpos(%s, f.term) > 0
                                  OR strpos(%s, f.term) > 0
                                  OR strpos(%s, f.term) > 0)
            """.formatted(FOLD.formatted("?::text"), FOLD.formatted("u.\"UserName\""),
                    FOLD.formatted("u.\"Email\""), FOLD.formatted("u.\"FullName\""));

    private final JdbcTemplate jdbc;

    public InternalUserListRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public long count(String keyword, String tier, Instant now) {
        return jdbc.queryForObject("SELECT count(*) " + FILTER, Long.class, now.atOffset(ZoneOffset.UTC), keyword, tier);
    }

    public List<Item> findPage(String keyword, String tier, Instant now, int size, long offset) {
        return jdbc.query("""
                SELECT p.*, ARRAY(
                    SELECT r."Name" FROM "UserRoles" ur JOIN "Roles" r ON r."Id" = ur."RoleId"
                    WHERE ur."UserId" = p."Id" ORDER BY r."Name"
                ) AS roles
                FROM (
                    SELECT u.*
                """ + FILTER + """
                    ORDER BY u."CreatedAt" DESC, u."Id" DESC LIMIT ? OFFSET ?
                ) p
                ORDER BY p."CreatedAt" DESC, p."Id" DESC
                """, (row, index) -> {
                    var expiry = row.getObject("VipExpiredAt", OffsetDateTime.class);
                    return new Item(row.getInt("Id"), row.getString("UserName"), row.getString("Email"),
                            row.getString("FullName"), List.of((String[]) row.getArray("roles").getArray()),
                            UserStatus.valueOf(row.getString("Status")), row.getString("tier"),
                            expiry == null ? null : expiry.toInstant(), row.getObject("CreatedAt", OffsetDateTime.class).toInstant());
                }, now.atOffset(ZoneOffset.UTC), keyword, tier, size, offset);
    }
}
