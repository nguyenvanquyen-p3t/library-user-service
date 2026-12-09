package com.library.userservice.membership;

import com.library.userservice.wallet.dto.WalletTopUpResult.Payment;
import java.time.Instant;
import java.util.UUID;

public record MembershipPurchaseResult(UUID purchaseId, String packageId, String price, int durationDays,
        String status, Payment payment, Instant appliedAt) {}
