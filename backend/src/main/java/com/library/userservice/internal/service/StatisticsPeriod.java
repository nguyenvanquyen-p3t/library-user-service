package com.library.userservice.internal.service;

import com.library.userservice.common.api.FieldViolation;
import com.library.userservice.common.exception.RequestValidationException;
import com.library.userservice.common.validation.ValidationCode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import org.springframework.util.MultiValueMap;

public record StatisticsPeriod(LocalDate from, LocalDate to, Granularity granularity, Instant now) {
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public enum Granularity { HOUR, DAY, WEEK, MONTH }
    public record Interval(LocalDateTime start, String from, String to, boolean isFuture) {}

    public static StatisticsPeriod parse(MultiValueMap<String, String> query, Instant now) {
        var errors = new ArrayList<FieldViolation>();
        var from = date("from", single(query, "from", errors), errors);
        var to = date("to", single(query, "to", errors), errors);
        var unit = single(query, "granularity", errors);
        Granularity granularity = null;
        if (unit != null) {
            try { granularity = Granularity.valueOf(unit); }
            catch (IllegalArgumentException invalid) {
                errors.add(new FieldViolation("granularity", ValidationCode.INVALID_VALUE));
            }
        }
        if (from != null && from.isAfter(now.atZone(ZONE).toLocalDate()))
            errors.add(new FieldViolation("from", ValidationCode.OUT_OF_RANGE));
        if (from != null && to != null && (from.isAfter(to) || granularity != null && !matches(from, to, granularity)))
            errors.add(new FieldViolation("to", ValidationCode.INVALID_VALUE));
        if (!errors.isEmpty()) throw new RequestValidationException(errors);
        return new StatisticsPeriod(from, to, granularity, now.truncatedTo(ChronoUnit.MICROS));
    }

    private static String single(MultiValueMap<String, String> query, String field, List<FieldViolation> errors) {
        var values = query.get(field);
        if (values == null) errors.add(new FieldViolation(field, ValidationCode.REQUIRED));
        else if (values.size() != 1) errors.add(new FieldViolation(field, ValidationCode.INVALID_VALUE));
        else return values.getFirst();
        return null;
    }

    private static LocalDate date(String field, String value, List<FieldViolation> errors) {
        if (value == null) return null;
        if (value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            try { return LocalDate.parse(value); }
            catch (DateTimeParseException invalid) { /* Ngày không tồn tại. */ }
        }
        errors.add(new FieldViolation(field, ValidationCode.INVALID_FORMAT));
        return null;
    }

    private static boolean matches(LocalDate from, LocalDate to, Granularity unit) {
        return switch (unit) {
            case HOUR -> from.equals(to);
            case DAY -> from.getDayOfWeek() == DayOfWeek.MONDAY && from.plusDays(6).equals(to);
            case WEEK -> from.getDayOfMonth() == 1 && from.with(TemporalAdjusters.lastDayOfMonth()).equals(to);
            case MONTH -> from.getDayOfYear() == 1 && from.with(TemporalAdjusters.lastDayOfYear()).equals(to);
        };
    }

    public List<Interval> intervals() {
        var result = new ArrayList<Interval>();
        var end = to.plusDays(1).atStartOfDay();
        var start = from.atStartOfDay();
        while (start.isBefore(end)) {
            var next = switch (granularity) {
                case HOUR -> start.plusHours(1);
                case DAY -> start.plusDays(1);
                case WEEK -> start.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
                case MONTH -> start.plusMonths(1);
            };
            if (next.isAfter(end)) next = end;
            var instant = start.atZone(ZONE).toInstant();
            boolean hourly = granularity == Granularity.HOUR;
            result.add(new Interval(start,
                    hourly ? instant.toString() : start.toLocalDate().toString(),
                    hourly ? next.atZone(ZONE).toInstant().toString() : next.toLocalDate().minusDays(1).toString(),
                    instant.isAfter(now)));
            start = next;
        }
        return result;
    }
}
