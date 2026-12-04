package com.library.userservice.wallet.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record DepositAmountRequest(
        @NotNull(message = "REQUIRED") @Min(value = 1, message = "OUT_OF_RANGE") Integer userId,
        @NotNull(message = "REQUIRED") @NotBlank(message = "NOT_BLANK")
        @Pattern(regexp = "[^\\x00]*", message = "INVALID_FORMAT") String borrowReference,
        @NotNull(message = "REQUIRED") @NotBlank(message = "NOT_BLANK")
        @Pattern(regexp = "[^\\x00]*", message = "INVALID_FORMAT") String operationKey,
        @NotNull(message = "REQUIRED") @Pattern(regexp = "[1-9][0-9]{0,18}", message = "INVALID_FORMAT")
        @DecimalMax(value = "9223372036854775807", message = "OUT_OF_RANGE") String amount
) {}
