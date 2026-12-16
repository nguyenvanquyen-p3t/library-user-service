package com.library.userservice.internal.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.library.userservice.user.persistence.UserStatus;
import java.time.Instant;
import java.util.List;

public record InternalUserPage(List<Item> items, int page, int size, long totalElements) {
    public InternalUserPage { items = List.copyOf(items); }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Item(int id, String userName, String email, String fullName, List<String> roles,
            UserStatus status, String membershipTier, Instant vipExpiredAt, Instant createdAt) {
        public Item { roles = List.copyOf(roles); }
    }
}
