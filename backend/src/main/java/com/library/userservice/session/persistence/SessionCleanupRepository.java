package com.library.userservice.session.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SessionCleanupRepository {
    public enum Phase { REFRESH_TOKENS, SESSIONS }
    public record Cursor(int userId, UUID sessionId) {}
    public record Batch(Cursor next, int deleted) {}

    private final NamedParameterJdbcTemplate jdbc;

    public SessionCleanupRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Batch deleteBatch(Phase phase, Instant cutoff, Cursor after, int limit) {
        String eligible = """
                (s."ExpiresAt" <= :cutoff OR s."RevokedAt" <= :cutoff)
                AND %s EXISTS (SELECT 1 FROM "RefreshTokens" t WHERE t."SessionId" = s."Id")
                """.formatted(phase == Phase.REFRESH_TOKENS ? "" : "NOT");
        var params = new MapSqlParameterSource("cutoff", Timestamp.from(cutoff)).addValue("limit", limit);
        String seek = "";
        if (after != null) {
            seek = "AND (s.\"UserId\", s.\"Id\") > (:userId, :sessionId)";
            params.addValue("userId", after.userId()).addValue("sessionId", after.sessionId());
        }

        // Khóa user trước như refresh/logout. LIMIT tính theo phiên, kể cả khi cùng chủ.
        var candidates = jdbc.query("""
                SELECT s."UserId", s."Id" FROM "UserSessions" s
                JOIN "Users" u ON u."Id" = s."UserId"
                WHERE %s %s
                ORDER BY s."UserId", s."Id" LIMIT :limit FOR UPDATE OF u SKIP LOCKED
                """.formatted(eligible, seek), params,
                (rs, row) -> new Cursor(rs.getInt(1), rs.getObject(2, UUID.class)));
        if (candidates.isEmpty()) return new Batch(null, 0);

        // Đọc lại điều kiện sau khóa user. Luôn tiến qua cả những phiên đang bị khóa.
        params.addValue("keys", candidates.stream().map(c -> new Object[]{c.userId(), c.sessionId()}).toList());
        String delete = switch (phase) {
            case REFRESH_TOKENS -> "DELETE FROM \"RefreshTokens\" WHERE \"SessionId\" IN (SELECT \"Id\" FROM due)";
            case SESSIONS -> "DELETE FROM \"UserSessions\" WHERE \"Id\" IN (SELECT \"Id\" FROM due)";
        };
        int deleted = jdbc.update("""
                WITH due AS (
                    SELECT s."Id" FROM "UserSessions" s
                    WHERE (s."UserId", s."Id") IN (:keys) AND %s
                    ORDER BY s."UserId", s."Id" FOR UPDATE OF s SKIP LOCKED
                )
                %s
                """.formatted(eligible, delete), params);
        return new Batch(candidates.getLast(), deleted);
    }
}
