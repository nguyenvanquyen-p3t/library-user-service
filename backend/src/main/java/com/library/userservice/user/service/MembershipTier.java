package com.library.userservice.user.service;

import java.time.Instant;

public final class MembershipTier {
    private MembershipTier() {}

    public static String effective(String storedTier, Instant vipExpiredAt, Instant now) {
        return "VIP".equals(storedTier) && vipExpiredAt != null && vipExpiredAt.isAfter(now) ? "VIP" : "FREE";
    }
}
