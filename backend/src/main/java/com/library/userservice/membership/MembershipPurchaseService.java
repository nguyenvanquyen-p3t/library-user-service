package com.library.userservice.membership;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.api.FieldViolation;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.common.exception.RequestValidationException;
import com.library.userservice.common.validation.ValidationCode;
import com.library.userservice.membership.AdminMembershipPackageClient.PackageTerms;
import com.library.userservice.membership.MembershipPurchaseRepository.Purchase;
import com.library.userservice.security.UserPrincipal;
import com.library.userservice.session.persistence.UserSessionRepository;
import com.library.userservice.user.persistence.RoleRepository;
import com.library.userservice.user.persistence.UserMembershipRepository;
import com.library.userservice.user.persistence.UserRepository;
import com.library.userservice.user.persistence.UserStatus;
import com.library.userservice.wallet.dto.VnpayIpnResponse;
import com.library.userservice.wallet.dto.WalletTopUpResult.Payment;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter.Purpose;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter.VerifiedIpn;
import com.library.userservice.wallet.persistence.VnpayPaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class MembershipPurchaseService {
    private final MembershipPurchaseRepository purchases;
    private final AdminMembershipPackageClient admin;
    private final VnpaySandboxAdapter adapter;
    private final VnpayPaymentRepository payments;
    private final UserRepository users;
    private final RoleRepository roles;
    private final UserSessionRepository sessions;
    private final UserMembershipRepository memberships;
    private final Clock clock;
    private final TransactionTemplate writeTransaction;

    public MembershipPurchaseService(MembershipPurchaseRepository purchases, AdminMembershipPackageClient admin,
            VnpaySandboxAdapter adapter, VnpayPaymentRepository payments, UserRepository users, RoleRepository roles,
            UserSessionRepository sessions, UserMembershipRepository memberships, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.purchases = purchases;
        this.admin = admin;
        this.adapter = adapter;
        this.payments = payments;
        this.users = users;
        this.roles = roles;
        this.sessions = sessions;
        this.memberships = memberships;
        this.clock = clock;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.writeTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public Creation create(UserPrincipal principal, String packageId, UUID key, String ip) {
        if (!principal.roles().contains("READER")) throw new ApplicationException(ErrorCode.ACCESS_DENIED);
        var existing = purchases.findByKey(principal.userId(), key);
        if (existing.isPresent()) return replay(existing.get(), packageId);

        // Đơn cũ có mã gói riêng vẫn được replay theo đúng key và mã đã lưu.
        if (!"VIP".equals(packageId))
            throw new RequestValidationException(List.of(new FieldViolation("packageId", ValidationCode.INVALID_VALUE)));
        var terms = admin.fetchVip();
        return writeTransaction.execute(transaction -> insert(principal, packageId, key, terms, ip));
    }

    private Creation insert(UserPrincipal principal, String packageId, UUID key, PackageTerms terms, String ip) {
        var user = users.findByIdForUpdate(principal.userId()).orElseThrow(MembershipPurchaseService::inactive);
        var now = clock.instant();
        if (user.getStatus() != UserStatus.ACTIVE) throw inactive();
        var session = sessions.findById(principal.sessionId()).orElseThrow(MembershipPurchaseService::inactive);
        if (!user.getId().equals(session.getUserId()) || session.getRevokedAt() != null || !now.isBefore(session.getExpiresAt()))
            throw inactive();
        if (!roles.findNamesByUserId(user.getId()).contains("READER"))
            throw new ApplicationException(ErrorCode.ACCESS_DENIED);
        var existing = purchases.findByKey(user.getId(), key);
        if (existing.isPresent()) return replay(existing.get(), packageId);
        if (terms.price() == 0) throw new ApplicationException(ErrorCode.MEMBERSHIP_PACKAGE_UNAVAILABLE);
        adapter.validatePaymentConfiguration();
        if (!adapter.amountAllowed(terms.price())) throw new ApplicationException(ErrorCode.SERVICE_UNAVAILABLE);

        var createdAt = now.truncatedTo(ChronoUnit.SECONDS);
        var expiresAt = createdAt.plusSeconds(900);
        var id = UUID.randomUUID();
        var url = adapter.paymentUrl(Purpose.MP, id, terms.price(), createdAt, expiresAt, ip);
        var purchase = purchases.insert(id, user.getId(), packageId, terms.price(), terms.durationDays(), key,
                adapter.source(), createdAt, expiresAt, url);
        return new Creation(true, result(purchase, clock.instant()));
    }

    private Creation replay(Purchase purchase, String packageId) {
        if (!purchase.packageId().equals(packageId)) throw new ApplicationException(ErrorCode.IDEMPOTENCY_CONFLICT);
        return new Creation(false, result(purchase, clock.instant()));
    }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public MembershipPurchaseResult get(int userId, UUID id) {
        var purchase = purchases.findOwned(userId, id)
                .orElseThrow(() -> new ApplicationException(ErrorCode.MEMBERSHIP_PURCHASE_NOT_FOUND));
        return result(purchase, clock.instant());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VnpayIpnResponse apply(VerifiedIpn ipn) {
        if (ipn.transaction() != null) payments.lock(ipn.source(), ipn.transaction());
        var found = purchases.lock(ipn.orderId());
        if (found.isEmpty()) return new VnpayIpnResponse("01", "Order not found");
        var purchase = found.get();
        if (!purchase.source().equals(ipn.source())) return new VnpayIpnResponse("99", "Invalid payment source");
        if (purchase.price() != ipn.amount()) return new VnpayIpnResponse("04", "Invalid amount");
        if (ipn.outcome() == null) return new VnpayIpnResponse("99", "Unresolved payment result");
        if (ipn.transaction() != null && payments.usedForTopUp(ipn.source(), ipn.transaction()))
            return new VnpayIpnResponse("99", "Payment transaction already used");

        if ("SUCCEEDED".equals(ipn.outcome())) {
            if (!ipn.paidWithin(purchase.createdAt(), purchase.expiresAt()))
                return new VnpayIpnResponse("99", "Payment outside request lifetime");
            if ("SUCCEEDED".equals(purchase.status())) {
                return ipn.transaction().equals(purchase.transaction()) && purchase.appliedAt() != null
                        ? new VnpayIpnResponse("02", "Order already confirmed")
                        : new VnpayIpnResponse("99", "Conflicting payment");
            }
            if (payments.usedForMembership(ipn.source(), ipn.transaction()))
                return new VnpayIpnResponse("99", "Payment transaction already used");
            var user = users.findByIdForUpdate(purchase.userId()).orElseThrow();
            var appliedAt = clock.instant();
            var previousExpiry = user.getVipExpiredAt();
            var base = "VIP".equals(user.getMembershipTier()) && previousExpiry != null && previousExpiry.isAfter(appliedAt)
                    ? previousExpiry : appliedAt;
            memberships.update(user.getId(), "VIP", base.plus(purchase.durationDays(), ChronoUnit.DAYS));
            purchases.apply(purchase.id(), ipn.transaction(), appliedAt);
            return VnpayIpnResponse.confirmed();
        }

        if ("SUCCEEDED".equals(purchase.status())) return new VnpayIpnResponse("99", "Conflicting payment result");
        if (ipn.transaction() != null && payments.usedForMembership(ipn.source(), ipn.transaction()))
            return new VnpayIpnResponse("99", "Payment transaction already used");
        if ("PENDING".equals(purchase.status())) {
            purchases.finish(purchase.id(), ipn.outcome());
            return VnpayIpnResponse.confirmed();
        }
        if (purchase.status().equals(ipn.outcome()) || "EXPIRED".equals(purchase.status()))
            return VnpayIpnResponse.confirmed();
        return new VnpayIpnResponse("99", "Conflicting payment result");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int expire() {
        return purchases.expire(clock.instant());
    }

    private static MembershipPurchaseResult result(Purchase purchase, Instant now) {
        String status = purchase.status();
        if ("PENDING".equals(status) && !now.isBefore(purchase.expiresAt())) status = "EXPIRED";
        var payment = "PENDING".equals(status) ? new Payment("VNPAY", purchase.paymentUrl(), purchase.expiresAt()) : null;
        return new MembershipPurchaseResult(purchase.id(), purchase.packageId(), Long.toString(purchase.price()),
                purchase.durationDays(), status, payment, purchase.appliedAt());
    }

    private static ApplicationException inactive() {
        return new ApplicationException(ErrorCode.SESSION_INACTIVE);
    }

    public record Creation(boolean created, MembershipPurchaseResult data) {}
}
