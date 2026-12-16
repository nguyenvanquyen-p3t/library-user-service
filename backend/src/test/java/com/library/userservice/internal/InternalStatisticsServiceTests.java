package com.library.userservice.internal;

import com.library.userservice.internal.persistence.InternalStatisticsRepository;
import com.library.userservice.internal.persistence.InternalStatisticsRepository.Overview;
import com.library.userservice.internal.persistence.InternalStatisticsRepository.Revenue;
import com.library.userservice.internal.service.InternalStatisticsService;
import com.library.userservice.internal.service.StatisticsPeriod;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class InternalStatisticsServiceTests {
    private final InternalStatisticsRepository repository = mock(InternalStatisticsRepository.class);
    private final InternalStatisticsService service = new InternalStatisticsService(repository);
    private final StatisticsPeriod period = StatisticsPeriodTests.period("2026-12-14", "2026-12-20", "DAY");

    @ParameterizedTest
    @CsvSource({"0,0,0", "10,0,0", "3,2,66.67", "32,1,3.13", "10,10,100"})
    void roundsPercentageOnce(long readers, long vip, String expected) {
        when(repository.overview(period.now())).thenReturn(new Overview(readers, readers, 0, readers, 0, 0, vip, 0));
        var data = service.users(period);
        assertThat(data.membership().vipPercentage()).isEqualByComparingTo(expected);
        assertThat(data.membership().free()).isEqualTo(readers - vip);
        assertThat(data.newUsers()).isZero();
        assertThat(data.series().getFirst().newUsers()).isZero();
        assertThat(data.series().getLast().newUsers()).isNull();
    }

    @Test void skipsFutureAndKeepsExactMoney() {
        var days = period.intervals();
        var amount = new Revenue(BigDecimal.valueOf(Long.MAX_VALUE), 1);
        when(repository.revenue(period)).thenReturn(Map.of(days.getFirst().start(), amount,
                days.get(2).start(), amount, days.get(3).start(), amount));
        var report = service.revenue(period);
        assertThat(report.totalRevenue()).isEqualTo("18446744073709551614");
        assertThat(report.successfulOrders()).isEqualTo(2);
        assertThat(report.series().get(1).revenue()).isEqualTo("0");
        assertThat(report.series().get(3).revenue()).isNull();
        assertThat(report.series().get(3).successfulOrders()).isNull();
    }
}
