package com.library.userservice.internal.service;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.internal.dto.InternalUserSummary;
import com.library.userservice.user.persistence.RoleRepository;
import com.library.userservice.user.persistence.UserRepository;
import com.library.userservice.user.service.MembershipTier;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InternalUserService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final Clock clock;

    public InternalUserService(UserRepository users, RoleRepository roles, Clock clock) {
        this.users = users;
        this.roles = roles;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public InternalUserSummary getUser(int id) {
        var user = users.findById(id).orElseThrow(() -> new ApplicationException(ErrorCode.USER_NOT_FOUND));
        var currentRoles = roles.findNamesByUserId(id);
        var expiry = user.getVipExpiredAt();
        var tier = MembershipTier.effective(user.getMembershipTier(), expiry, clock.instant());
        return new InternalUserSummary(user.getId(), user.getUserName(), user.getFullName(), user.getStatus(),
                currentRoles, tier, expiry);
    }
}
