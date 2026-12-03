package com.library.userservice.user.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.library.userservice.user.persistence.UserStatus;
import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record UserProfileWithWallet(int id, String userName, String email, String fullName, String phoneNumber,
        UserStatus status, List<String> roles, boolean hasPassword, List<String> linkedProviders,
        String membershipTier, Instant vipExpiredAt, WalletBalances wallet) {

    public UserProfileWithWallet(UserProfile profile, String membershipTier, Instant vipExpiredAt, WalletBalances wallet) {
        this(profile.id(), profile.userName(), profile.email(), profile.fullName(), profile.phoneNumber(),
                profile.status(), profile.roles(), profile.hasPassword(), profile.linkedProviders(), membershipTier,
                vipExpiredAt, wallet);
    }

    public record WalletBalances(String availableBalance, String heldBalance) {}
}
