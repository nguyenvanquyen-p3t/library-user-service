package com.library.userservice.internal.service;

import com.library.userservice.internal.dto.MembershipRevenueStatistics;
import com.library.userservice.internal.dto.UserStatistics;
import com.library.userservice.internal.persistence.InternalStatisticsRepository;
import com.library.userservice.internal.persistence.InternalStatisticsRepository.Revenue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class InternalStatisticsService {
    private static final Revenue EMPTY = new Revenue(BigDecimal.ZERO, 0);
    private final InternalStatisticsRepository statistics;

    public InternalStatisticsService(InternalStatisticsRepository statistics) { this.statistics = statistics; }

    public UserStatistics users(StatisticsPeriod period) {
        var overview = statistics.overview(period.now());
        var counts = statistics.registrations(period);
        var series = new ArrayList<UserStatistics.SeriesItem>();
        long newUsers = 0;
        for (var interval : period.intervals()) {
            Long count = interval.isFuture() ? null : counts.getOrDefault(interval.start(), 0L);
            if (count != null) newUsers += count;
            series.add(new UserStatistics.SeriesItem(interval.from(), interval.to(), count, interval.isFuture()));
        }
        var roles = new UserStatistics.UsersByRole(overview.readers(), overview.librarians(), overview.admins());
        var percentage = overview.readers() == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(overview.vipActive())
                .movePointRight(2).divide(BigDecimal.valueOf(overview.readers()), 2, RoundingMode.HALF_UP);
        var membership = new UserStatistics.Membership(overview.readers(), overview.readers() - overview.vipActive(),
                overview.vipActive(), overview.vipExpired(), percentage);
        return new UserStatistics(overview.total(), overview.active(), overview.banned(), newUsers, roles, membership, series);
    }

    public MembershipRevenueStatistics revenue(StatisticsPeriod period) {
        var amounts = statistics.revenue(period);
        var series = new ArrayList<MembershipRevenueStatistics.SeriesItem>();
        BigDecimal total = BigDecimal.ZERO;
        long orders = 0;
        for (var interval : period.intervals()) {
            var amount = interval.isFuture() ? null : amounts.getOrDefault(interval.start(), EMPTY);
            if (amount != null) {
                total = total.add(amount.amount());
                orders += amount.orders();
            }
            series.add(new MembershipRevenueStatistics.SeriesItem(interval.from(), interval.to(),
                    amount == null ? null : amount.amount().toPlainString(),
                    amount == null ? null : amount.orders(), interval.isFuture()));
        }
        var tiers = new MembershipRevenueStatistics.RevenueByTier("0", total.toPlainString());
        return new MembershipRevenueStatistics("VND", total.toPlainString(), orders, tiers, series);
    }
}
