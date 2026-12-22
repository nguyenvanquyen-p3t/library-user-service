package com.library.userservice.internal.persistence;

import com.library.userservice.internal.service.StatisticsPeriod;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InternalStatisticsRepository {
    private final JdbcTemplate jdbc;

    public InternalStatisticsRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record Overview(long total, long active, long banned, long readers, long librarians, long admins,
            long vipActive, long vipExpired) {}
    public record Revenue(BigDecimal amount, long orders) {}

    public Overview overview(Instant now) {
        var at = now.atOffset(ZoneOffset.UTC);
        return jdbc.queryForObject("""
                WITH roles AS (
                    SELECT ur."UserId", bool_or(r."Name" = 'READER') AS reader,
                           bool_or(r."Name" = 'LIBRARIAN') AS librarian, bool_or(r."Name" = 'ADMIN') AS admin
                    FROM "UserRoles" ur JOIN "Roles" r ON r."Id" = ur."RoleId"
                    GROUP BY ur."UserId"
                )
                SELECT count(*) AS total, count(*) FILTER (WHERE "Status" = 'ACTIVE') AS active,
                       count(*) FILTER (WHERE "Status" = 'BANNED') AS banned,
                       count(*) FILTER (WHERE reader) AS readers,
                       count(*) FILTER (WHERE librarian) AS librarians,
                       count(*) FILTER (WHERE admin) AS admins,
                       count(*) FILTER (WHERE reader AND "MembershipTier" = 'VIP' AND "VipExpiredAt" > ?) AS vip_active,
                       count(*) FILTER (WHERE reader AND "MembershipTier" = 'VIP' AND "VipExpiredAt" <= ?) AS vip_expired
                FROM "Users" u LEFT JOIN roles ON roles."UserId" = u."Id"
                WHERE u."Status" <> 'DELETED'
                """, (row, i) -> new Overview(row.getLong("total"), row.getLong("active"), row.getLong("banned"),
                        row.getLong("readers"), row.getLong("librarians"), row.getLong("admins"),
                        row.getLong("vip_active"), row.getLong("vip_expired")), at, at);
    }

    public Map<LocalDateTime, Long> registrations(StatisticsPeriod period) {
        var counts = new HashMap<LocalDateTime, Long>();
        jdbc.query("""
                SELECT greatest(date_trunc(?, "CreatedAt" AT TIME ZONE ?), ?::timestamp) AS start_at, count(*) AS users
                FROM "Users"
                WHERE "Status" <> 'DELETED' AND "CreatedAt" >= ? AND "CreatedAt" < ? AND "CreatedAt" <= ?
                GROUP BY 1
                """, row -> {
            counts.put(row.getObject("start_at", LocalDateTime.class), row.getLong("users"));
        }, parameters(period));
        return counts;
    }

    public Map<LocalDateTime, Revenue> revenue(StatisticsPeriod period) {
        var totals = new HashMap<LocalDateTime, Revenue>();
        jdbc.query("""
                SELECT greatest(date_trunc(?, "AppliedAt" AT TIME ZONE ?), ?::timestamp) AS start_at,
                       sum("Price") AS revenue, count(*) AS orders
                FROM "MembershipPurchases"
                WHERE "Status" = 'SUCCEEDED' AND "AppliedAt" >= ? AND "AppliedAt" < ? AND "AppliedAt" <= ?
                GROUP BY 1
                """, row -> {
            totals.put(row.getObject("start_at", LocalDateTime.class),
                    new Revenue(row.getBigDecimal("revenue"), row.getLong("orders")));
        }, parameters(period));
        return totals;
    }

    // greatest cắt tuần đầu tại đầu tháng. Chỉ phân nhóm theo giờ Việt Nam, lọc trực tiếp trên timestamptz.
    private static Object[] parameters(StatisticsPeriod period) {
        var zone = StatisticsPeriod.ZONE;
        return new Object[] { period.granularity().name().toLowerCase(Locale.ROOT), zone.getId(),
                period.from().atStartOfDay(), period.from().atStartOfDay(zone).toOffsetDateTime(),
                period.to().plusDays(1).atStartOfDay(zone).toOffsetDateTime(), period.now().atOffset(ZoneOffset.UTC) };
    }
}
