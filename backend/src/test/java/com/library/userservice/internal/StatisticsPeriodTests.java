package com.library.userservice.internal;

import com.library.userservice.common.exception.RequestValidationException;
import com.library.userservice.internal.service.StatisticsPeriod;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import static org.assertj.core.api.Assertions.*;

class StatisticsPeriodTests {
    private static final Instant NOW = Instant.parse("2026-12-15T17:00:00.000000999Z");

    @Test void cutsWeeksAtMonthEdgesAndHandlesLeapYears() {
        var weeks = period("2026-11-01", "2026-11-30", "WEEK").intervals();
        assertThat(weeks).extracting(StatisticsPeriod.Interval::from)
                .containsExactly("2026-11-01", "2026-11-02", "2026-11-09", "2026-11-16", "2026-11-23", "2026-11-30");
        assertThat(weeks).extracting(StatisticsPeriod.Interval::to)
                .containsExactly("2026-11-01", "2026-11-08", "2026-11-15", "2026-11-22", "2026-11-29", "2026-11-30");
        assertThat(period("2021-02-01", "2021-02-28", "WEEK").intervals()).hasSize(4);
        var leap = period("2024-02-01", "2024-02-29", "WEEK").intervals();
        assertThat(leap).hasSize(5);
        assertThat(leap.getLast().to()).isEqualTo("2024-02-29");
        var months = period("2024-01-01", "2024-12-31", "MONTH").intervals();
        assertThat(months).hasSize(12);
        assertThat(months.get(1).to()).isEqualTo("2024-02-29");
        assertThat(months.getLast().to()).isEqualTo("2024-12-31");
    }

    @Test void vietnamMidnightStartsTheFirstHourAndKeepsFullBounds() {
        var day = period("2026-12-16", "2026-12-16", "HOUR");
        assertThat(day.now()).isEqualTo("2026-12-15T17:00:00Z");
        var hours = day.intervals();
        assertThat(hours).hasSize(24);
        assertThat(hours.getFirst().from()).isEqualTo("2026-12-15T17:00:00Z");
        assertThat(hours.getFirst().to()).isEqualTo("2026-12-15T18:00:00Z");
        assertThat(hours.getFirst().isFuture()).isFalse();
        assertThat(hours.get(1).isFuture()).isTrue();
        assertThat(hours.getLast().to()).isEqualTo("2026-12-16T17:00:00Z");
        var days = period("2026-12-14", "2026-12-20", "DAY").intervals();
        assertThat(days).hasSize(7);
        assertThat(days.get(2).isFuture()).isFalse();
        assertThat(days.get(3).isFuture()).isTrue();
        assertThat(days.getLast().to()).isEqualTo("2026-12-20");
        assertThat(period("2026-12-01", "2026-12-31", "WEEK").intervals().get(2).to()).isEqualTo("2026-12-20");
    }

    @Test void rejectsIncompletePeriodsAndInvalidDates() {
        for (String[] input : new String[][] {
                {"2026-12-16","2026-12-17","HOUR"}, {"2026-12-15","2026-12-21","DAY"},
                {"2026-12-14","2026-12-19","DAY"}, {"2026-12-01","2026-12-16","WEEK"},
                {"2026-12-02","2026-12-31","WEEK"}, {"2026-01-01","2026-12-30","MONTH"},
                {"2026-01-02","2026-12-31","MONTH"}, {"2026-12-16","2026-12-15","HOUR"}}) {
            assertThatThrownBy(() -> period(input[0], input[1], input[2]))
                    .isInstanceOfSatisfying(RequestValidationException.class, ex ->
                            assertThat(ex.errors()).extracting(e -> e.field() + ":" + e.code()).containsExactly("to:INVALID_VALUE"));
        }
        for (var date : new String[]{"2026-02-29", "2026-13-01", "2026-2-01", " 2026-01-01", "2026-12-01T00:00:00Z"})
            assertThatThrownBy(() -> period(date, date, "HOUR")).isInstanceOf(RequestValidationException.class);
    }

    static StatisticsPeriod period(String from, String to, String granularity) {
        var query = new LinkedMultiValueMap<String, String>();
        query.add("from", from);
        query.add("to", to);
        query.add("granularity", granularity);
        return StatisticsPeriod.parse(query, NOW);
    }
}
