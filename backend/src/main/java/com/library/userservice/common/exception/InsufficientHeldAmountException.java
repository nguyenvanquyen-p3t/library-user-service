package com.library.userservice.common.exception;

import com.library.userservice.common.api.ErrorCode;

public final class InsufficientHeldAmountException extends ApplicationException {
    private final long remainingAmount;

    public InsufficientHeldAmountException(long remainingAmount) {
        super(ErrorCode.INSUFFICIENT_HELD_AMOUNT);
        this.remainingAmount = remainingAmount;
    }

    public long remainingAmount() { return remainingAmount; }
}
