package com.library.userservice.internal.service;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.api.FieldViolation;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.common.exception.RequestValidationException;
import com.library.userservice.common.validation.ValidationCode;
import com.library.userservice.internal.dto.MembershipUpdateRequest;
import com.library.userservice.internal.dto.MembershipUpdateResult;
import com.library.userservice.security.AdminActor;
import com.library.userservice.security.InternalService;
import com.library.userservice.security.AdminActorAuthenticator;
import com.library.userservice.user.persistence.RoleRepository;
import com.library.userservice.user.persistence.User;
import com.library.userservice.user.persistence.UserMembershipRepository;
import com.library.userservice.user.persistence.UserRepository;
import com.library.userservice.user.persistence.UserStatus;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class InternalUserMembershipService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final UserMembershipRepository memberships;
    private final AdminActorAuthenticator actors;
    private final UserMembershipAudit audit;
    private final Clock clock;

    public InternalUserMembershipService(UserRepository users, RoleRepository roles, UserMembershipRepository memberships,
            AdminActorAuthenticator actors, UserMembershipAudit audit, Clock clock) {
        this.users = users; this.roles = roles; this.memberships = memberships;
        this.actors = actors; this.audit = audit; this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MembershipUpdateResult updateMembership(InternalService caller, AdminActor actor, int id, MembershipUpdateRequest request) {
        var locked = new HashMap<Integer, User>();
        IntStream.of(actor.userId(), id).distinct().sorted().forEach(userId ->
                users.findByIdForUpdate(userId).ifPresent(user -> locked.put(userId, user)));
        var now = clock.instant();
        actors.authenticateAt(actor.accessToken(), now);
        var target = locked.get(id);
        if (target == null) throw new ApplicationException(ErrorCode.USER_NOT_FOUND);
        if (target.getStatus() == UserStatus.DELETED) throw new ApplicationException(ErrorCode.STATUS_CONFLICT);
        if (!roles.findNamesByUserId(id).contains("READER")) throw new ApplicationException(ErrorCode.ACCESS_DENIED);
        var expiry = request.validatedExpiry();
        if (expiry != null && !expiry.isAfter(now))
            throw new RequestValidationException(List.of(new FieldViolation("vipExpiredAt", ValidationCode.OUT_OF_RANGE)));
        var before = new MembershipUpdateResult(id, target.getMembershipTier(), target.getVipExpiredAt());
        if (request.membershipTier() == MembershipUpdateRequest.Tier.FREE) expiry = before.vipExpiredAt();
        var tier = request.membershipTier().name();
        var result = tier.equals(before.membershipTier()) && Objects.equals(expiry, before.vipExpiredAt())
                ? before : memberships.update(id, tier, expiry);
        var requestId = UUID.randomUUID();
        var reason = request.normalizedReason();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try { audit.record(caller, requestId, actor.userId(), before, result, reason, now); }
                catch (RuntimeException ignored) { /* Audit ngoài database không đảo kết quả đã commit. */ }
            }
        });
        return result;
    }
}
