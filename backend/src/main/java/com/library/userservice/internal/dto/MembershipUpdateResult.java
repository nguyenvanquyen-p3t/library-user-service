package com.library.userservice.internal.dto;

import java.time.Instant;

public record MembershipUpdateResult(int id, String membershipTier, Instant vipExpiredAt) {}
