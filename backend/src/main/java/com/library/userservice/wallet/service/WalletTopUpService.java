package com.library.userservice.wallet.service;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.security.UserPrincipal;
import com.library.userservice.session.persistence.UserSessionRepository;
import com.library.userservice.user.persistence.UserRepository;
import com.library.userservice.user.persistence.UserStatus;
import com.library.userservice.wallet.dto.VnpayIpnResponse;
import com.library.userservice.wallet.dto.WalletTopUpResult;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter.Purpose;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter.VerifiedIpn;
import com.library.userservice.wallet.persistence.WalletTopUpRepository;
import com.library.userservice.wallet.persistence.VnpayPaymentRepository;
import com.library.userservice.wallet.persistence.WalletTopUpRepository.TopUp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletTopUpService {
    private final WalletTopUpRepository topUps;
    private final VnpayPaymentRepository payments;
    private final UserRepository users;
    private final UserSessionRepository sessions;
    private final VnpaySandboxAdapter adapter;
    private final Clock clock;

    public WalletTopUpService(WalletTopUpRepository topUps, UserRepository users, UserSessionRepository sessions,
            VnpaySandboxAdapter adapter, Clock clock, VnpayPaymentRepository payments) {
        this.topUps = topUps; this.users = users; this.sessions = sessions; this.adapter = adapter; this.clock = clock;
        this.payments = payments;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public WalletTopUpResult.Creation create(UserPrincipal principal, long amount, UUID key, String ip) {
        var user = users.findByIdForUpdate(principal.userId()).orElseThrow(WalletTopUpService::inactive);
        var now = clock.instant();
        if (user.getStatus() != UserStatus.ACTIVE) throw inactive();
        var session = sessions.findById(principal.sessionId()).orElseThrow(WalletTopUpService::inactive);
        if (!Integer.valueOf(principal.userId()).equals(session.getUserId()) || session.getRevokedAt() != null
                || !now.isBefore(session.getExpiresAt())) throw inactive();
        requireWallet(principal.userId());
        var existing = topUps.findByKey(principal.userId(), key);
        if (existing.isPresent()) {
            if (existing.get().amount() != amount) throw new ApplicationException(ErrorCode.IDEMPOTENCY_CONFLICT);
            return new WalletTopUpResult.Creation(false, result(existing.get(), clock.instant()));
        }
        adapter.validateNewAmount(amount);
        var created = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        var expires = created.plusSeconds(900);
        var id = UUID.randomUUID();
        var url = adapter.paymentUrl(Purpose.WT, id, amount, created, expires, ip);
        var saved = topUps.insert(id, principal.userId(), amount, key, adapter.source(), created, expires, url);
        return new WalletTopUpResult.Creation(true, result(saved, clock.instant()));
    }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public WalletTopUpResult.Read get(UserPrincipal principal, UUID id) {
        requireWallet(principal.userId());
        var row = topUps.findOwned(principal.userId(), id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.WALLET_TOP_UP_NOT_FOUND));
        var value = result(row, clock.instant());
        return new WalletTopUpResult.Read(value.topUpId(), value.amount(), value.status(), value.payment(), row.creditedAt());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VnpayIpnResponse apply(VerifiedIpn ipn) {
        if (ipn.transaction() != null) payments.lock(ipn.source(), ipn.transaction());
        var optional = topUps.lockTopUp(ipn.orderId());
        if (optional.isEmpty()) return response("01", "Order not found");
        var row = optional.get();
        if (!row.source().equals(ipn.source())) return response("99", "Invalid payment source");
        if (row.amount() != ipn.amount()) return response("04", "Invalid amount");
        if (ipn.outcome() == null) return response("99", "Unresolved payment result");
        if (ipn.transaction() != null && payments.usedForMembership(ipn.source(), ipn.transaction()))
            return response("99", "Payment transaction already used");
        if ("SUCCEEDED".equals(ipn.outcome())) {
            if (!ipn.paidWithin(row.createdAt(), row.expiresAt()))
                return response("99", "Payment outside request lifetime");
            if ("SUCCEEDED".equals(row.status())) {
                if (ipn.transaction().equals(row.transaction())
                        && topUps.findPayment(ipn.source(), ipn.transaction()).filter(ledger -> ledger.matches(row)).isPresent())
                    return response("02", "Order already confirmed");
                return response("99", "Conflicting payment");
            }
            if (payments.usedForTopUp(ipn.source(), ipn.transaction())) return response("99", "Payment transaction already used");
            var balance = topUps.lockWallet(row.userId());
            if (balance.isEmpty()) return response("99", "Wallet unavailable");
            if (balance.get() > Long.MAX_VALUE - row.amount()) return response("99", "Wallet balance overflow");
            topUps.credit(row, ipn.transaction(), clock.instant());
            return VnpayIpnResponse.confirmed();
        }
        if ("SUCCEEDED".equals(row.status())) return response("99", "Conflicting payment result");
        if (ipn.transaction() != null && payments.usedForTopUp(ipn.source(), ipn.transaction()))
            return response("99", "Payment transaction already used");
        if ("PENDING".equals(row.status())) {
            topUps.finish(row.id(), ipn.outcome());
            return VnpayIpnResponse.confirmed();
        }
        // Chủ dự án chốt: EXPIRED nhận kết quả thất bại/hủy hợp lệ không cần retry.
        if (row.status().equals(ipn.outcome()) || "EXPIRED".equals(row.status())) return VnpayIpnResponse.confirmed();
        return response("99", "Conflicting payment result");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int expire() { return topUps.expire(clock.instant()); }

    private void requireWallet(int userId) {
        if (!topUps.walletExists(userId)) throw new ApplicationException(ErrorCode.ACCESS_DENIED);
    }

    private WalletTopUpResult result(TopUp row, Instant now) {
        String status = "PENDING".equals(row.status()) && !now.isBefore(row.expiresAt()) ? "EXPIRED" : row.status();
        var payment = "PENDING".equals(status) ? new WalletTopUpResult.Payment("VNPAY", row.paymentUrl(), row.expiresAt()) : null;
        return new WalletTopUpResult(row.id(), Long.toString(row.amount()), status, payment);
    }
    private static VnpayIpnResponse response(String code, String message) { return new VnpayIpnResponse(code, message); }
    private static ApplicationException inactive() { return new ApplicationException(ErrorCode.SESSION_INACTIVE); }
}
