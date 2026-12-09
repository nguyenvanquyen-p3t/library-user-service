package com.library.userservice.common.validation;

import com.library.userservice.common.api.FieldViolation;
import com.library.userservice.common.exception.RequestValidationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public final class PaymentRequestIds {
    private static final String KEY = "Idempotency-Key";
    private static final Pattern UUID_FORMAT =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private PaymentRequestIds() {}

    public static UUID idempotencyKey(HttpServletRequest request) {
        var values = Collections.list(request.getHeaders(KEY));
        if (values.isEmpty()) throw invalid(KEY, ValidationCode.REQUIRED);
        if (values.size() != 1) throw invalid(KEY, ValidationCode.INVALID_FORMAT);
        return parse(KEY, values.getFirst());
    }

    public static UUID parse(String field, String value) {
        if (!UUID_FORMAT.matcher(value).matches()) throw invalid(field, ValidationCode.INVALID_FORMAT);
        return UUID.fromString(value);
    }

    private static RequestValidationException invalid(String field, ValidationCode code) {
        return new RequestValidationException(List.of(new FieldViolation(field, code)));
    }
}
