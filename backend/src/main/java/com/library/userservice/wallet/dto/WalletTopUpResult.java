package com.library.userservice.wallet.dto;

import java.time.Instant;
import java.util.UUID;

public record WalletTopUpResult(UUID topUpId, String amount, String status, Payment payment) {
    public record Payment(String provider, String paymentUrl, Instant expiresAt) {
        @Override public String toString() { return "Payment[provider=" + provider + ", paymentUrl=REDACTED]"; }
    }
    public record Read(UUID topUpId, String amount, String status, Payment payment, Instant creditedAt) {}
    public record Creation(boolean created, WalletTopUpResult data) {}
}
