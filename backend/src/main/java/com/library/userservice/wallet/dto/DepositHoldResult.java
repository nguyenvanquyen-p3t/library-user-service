package com.library.userservice.wallet.dto;

public record DepositHoldResult(long transactionId, String availableDelta, String heldDelta) {}
