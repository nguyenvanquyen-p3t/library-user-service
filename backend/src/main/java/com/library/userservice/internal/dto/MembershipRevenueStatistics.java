package com.library.userservice.internal.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

public record MembershipRevenueStatistics(String currency, String totalRevenue, long successfulOrders,
        RevenueByTier revenueByTier, List<SeriesItem> series) {
    public record RevenueByTier(String FREE, String VIP) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record SeriesItem(String from, String to, String revenue, Long successfulOrders, boolean isFuture) {}
}
