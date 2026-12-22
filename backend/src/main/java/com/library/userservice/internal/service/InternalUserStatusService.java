package com.library.userservice.internal.service;

import com.library.userservice.auth.persistence.RefreshTokenRepository;
import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.internal.dto.UserStatusRequest;
import com.library.userservice.internal.dto.UserStatusResult;
import com.library.userservice.internal.persistence.AccountDeletionRepository;
import com.library.userservice.security.AdminActor;
import com.library.userservice.security.InternalService;
import com.library.userservice.security.AdminActorAuthenticator;
import com.library.userservice.session.persistence.UserSessionRepository;
import com.library.userservice.user.persistence.RoleRepository;
import com.library.userservice.user.persistence.User;
import com.library.userservice.user.persistence.UserRepository;
import com.library.userservice.user.persistence.UserStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class InternalUserStatusService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final UserSessionRepository sessions;
    private final RefreshTokenRepository tokens;
    private final AdminActorAuthenticator actors;
    private final UserStatusAudit audit;
    private final Clock clock;
    private final AccountDeletionRepository deletion;

    public InternalUserStatusService(UserRepository users, RoleRepository roles, UserSessionRepository sessions,
            RefreshTokenRepository tokens, AdminActorAuthenticator actors, UserStatusAudit audit, Clock clock,
            AccountDeletionRepository deletion) {
        this.users = users; this.roles = roles; this.sessions = sessions; this.tokens = tokens;
        this.actors = actors; this.audit = audit; this.clock = clock;
        this.deletion = deletion;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserStatusResult updateStatus(InternalService caller, AdminActor actor, int id, UserStatusRequest request) {
        var locked = new HashMap<Integer, User>();
        // Không đọc entity trước khóa; thứ tự chung tránh deadlock khi hai ADMIN thao tác chéo.
        IntStream.of(actor.userId(), id).distinct().sorted().forEach(userId ->
                users.findByIdForUpdate(userId).ifPresent(user -> locked.put(userId, user)));
        var now = clock.instant();
        actors.authenticateAt(actor.accessToken(), now);
        var target = locked.get(id);
        if (target == null) throw new ApplicationException(ErrorCode.USER_NOT_FOUND);
        var before = target.getStatus();
        if (before == UserStatus.DELETED && request.status() != before)
            throw new ApplicationException(ErrorCode.STATUS_CONFLICT);
        if (request.status() != UserStatus.ACTIVE && roles.findNamesByUserId(id).contains("ADMIN"))
            throw new ApplicationException(ErrorCode.ACCESS_DENIED);
        if (before != request.status()) {
            if (request.status() == UserStatus.DELETED) requireDeletable(id, target, now);
            target.setStatus(request.status());
            users.save(target);
            if (request.status() != UserStatus.ACTIVE) {
                tokens.revokeActiveByUser(id, now);
                sessions.revokeActiveByUser(id, now, request.status() == UserStatus.DELETED
                        ? "ACCOUNT_DELETED" : "ACCOUNT_BANNED");
            }
        }
        var result = new UserStatusResult(id, target.getStatus());
        var requestId = UUID.randomUUID();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                // Log ngoài database không nguyên tử/bền vững; lỗi log không đảo kết quả commit.
                try { audit.record(caller, requestId, actor.userId(), id, before, result.status(), now); }
                catch (RuntimeException ignored) { /* Không đưa exception chứa thông tin nội bộ ra response. */ }
            }
        });
        return result;
    }

    private void requireDeletable(int id, User target, Instant now) {
        var wallet = deletion.lockWallet(id);
        if (wallet.isPresent()) {
            if (wallet.get().available() > 0) throw new ApplicationException(ErrorCode.ACCOUNT_HAS_WALLET_BALANCE);
            if (wallet.get().held() > 0) throw new ApplicationException(ErrorCode.ACCOUNT_HAS_HELD_BALANCE);
        }
        if (deletion.hasPendingPayment(id)) throw new ApplicationException(ErrorCode.ACCOUNT_HAS_PENDING_PAYMENT);
        if ("VIP".equals(target.getMembershipTier()) && target.getVipExpiredAt() != null && target.getVipExpiredAt().isAfter(now))
            throw new ApplicationException(ErrorCode.ACCOUNT_HAS_ACTIVE_VIP);
    }
}
