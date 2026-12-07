package com.library.userservice.wallet.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record WalletTopUpRequest(
        @NotNull(message = "REQUIRED") @Pattern(regexp = "[1-9][0-9]{0,18}", message = "INVALID_FORMAT")
        @DecimalMax(value = "9223372036854775807", message = "OUT_OF_RANGE") String amount
) {}
