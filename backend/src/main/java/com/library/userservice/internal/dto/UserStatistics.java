package com.library.userservice.internal.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

public record UserStatistics(long totalUsers, long activeUsers, long bannedUsers, long newUsers,
        UsersByRole usersByRole, Membership membership, List<SeriesItem> series) {
    public record UsersByRole(long READER, long LIBRARIAN, long ADMIN) {}
    public record Membership(long totalReaders, long free, long vipActive, long vipExpired, BigDecimal vipPercentage) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record SeriesItem(String from, String to, Long newUsers, boolean isFuture) {}
}
