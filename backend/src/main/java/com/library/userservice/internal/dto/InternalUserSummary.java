package com.library.userservice.internal.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.library.userservice.user.persistence.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record InternalUserSummary(int id, String userName, String fullName, UserStatus status, List<String> roles,
        String membershipTier, Instant vipExpiredAt) {
    public InternalUserSummary {
        Objects.requireNonNull(userName, "userName");
        Objects.requireNonNull(fullName, "fullName");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(membershipTier, "membershipTier");
        roles = List.copyOf(roles);
        if (id <= 0) throw new IllegalArgumentException("ID phải dương");
    }
}

