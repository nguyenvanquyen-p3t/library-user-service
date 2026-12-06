package com.library.userservice.internal.dto;

import com.library.userservice.common.api.FieldViolation;
import com.library.userservice.common.exception.RequestValidationException;
import com.library.userservice.common.validation.ValidationCode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;

public record MembershipUpdateRequest(Tier membershipTier, String vipExpiredAt, String reason) {
    public enum Tier { FREE, VIP }

    /** Chỉ kiểm tra cấu trúc; thời hạn tương lai được kiểm tra lại dưới khóa user. */
    public Instant validatedExpiry() {
        var errors = new ArrayList<FieldViolation>();
        if (membershipTier == null) errors.add(new FieldViolation("membershipTier", ValidationCode.REQUIRED));
        if (reason == null) errors.add(new FieldViolation("reason", ValidationCode.REQUIRED));
        else if (reason.codePoints().anyMatch(c -> Character.isISOControl(c) || c == 0x2028 || c == 0x2029))
            errors.add(new FieldViolation("reason", ValidationCode.INVALID_FORMAT));
        else if (reason.strip().isBlank()) errors.add(new FieldViolation("reason", ValidationCode.NOT_BLANK));
        else if (reason.strip().length() > 500) errors.add(new FieldViolation("reason", ValidationCode.INVALID_LENGTH));
        Instant expiry = null;
        if (membershipTier == Tier.FREE && vipExpiredAt != null)
            errors.add(new FieldViolation("vipExpiredAt", ValidationCode.INVALID_VALUE));
        if (membershipTier == Tier.VIP) {
            if (vipExpiredAt == null) errors.add(new FieldViolation("vipExpiredAt", ValidationCode.REQUIRED));
            else {
                try {
                    if (!vipExpiredAt.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?(Z|[+-][0-9]{2}:[0-9]{2})"))
                        throw new DateTimeParseException("Date-time không hợp lệ", "", 0);
                    var parsed = OffsetDateTime.parse(vipExpiredAt);
                    if (parsed.getYear() < 1) throw new DateTimeParseException("Date-time không hợp lệ", "", 0);
                    expiry = parsed.toInstant().truncatedTo(ChronoUnit.MICROS);
                } catch (DateTimeParseException exception) {
                    errors.add(new FieldViolation("vipExpiredAt", ValidationCode.INVALID_FORMAT));
                }
            }
        }
        if (!errors.isEmpty()) throw new RequestValidationException(errors);
        return expiry;
    }

    public String normalizedReason() { return reason.strip(); }
}
