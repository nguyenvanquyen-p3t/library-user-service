package com.library.userservice.common.exception;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.api.FieldViolation;
import java.util.List;

/** Lỗi theo trường được kiểm tra trong luồng nghiệp vụ, kể cả sau khi chờ khóa. */
public class RequestValidationException extends ApplicationException {
    private final List<FieldViolation> errors;

    public RequestValidationException(List<FieldViolation> errors) {
        super(ErrorCode.VALIDATION_ERROR);
        this.errors = List.copyOf(errors);
        if (this.errors.isEmpty()) throw new IllegalArgumentException("Danh sách lỗi không được rỗng");
    }

    public List<FieldViolation> errors() { return errors; }
}
