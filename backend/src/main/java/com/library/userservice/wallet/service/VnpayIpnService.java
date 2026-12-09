package com.library.userservice.wallet.service;

import com.library.userservice.membership.MembershipPurchaseService;
import com.library.userservice.wallet.dto.VnpayIpnResponse;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter;
import java.time.Instant;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class VnpayIpnService {
    private final VnpaySandboxAdapter adapter;
    private final WalletTopUpService topUps;
    private final MembershipPurchaseService memberships;

    public VnpayIpnService(VnpaySandboxAdapter adapter, WalletTopUpService topUps, MembershipPurchaseService memberships) {
        this.adapter = adapter;
        this.topUps = topUps;
        this.memberships = memberships;
    }

    // Bắt cả lỗi COMMIT sau khi proxy transactional đã hoàn tất/rollback.
    public VnpayIpnResponse receive(String query, Instant receivedAt) {
        VnpaySandboxAdapter.VerifiedIpn verified = null;
        VnpaySandboxAdapter.RejectionContext rejectedContext = null;
        VnpayIpnResponse result;
        try {
            verified = adapter.verify(query, receivedAt);
            result = switch (verified.purpose()) {
                case WT -> topUps.apply(verified);
                case MP -> memberships.apply(verified);
            };
        } catch (VnpaySandboxAdapter.RejectedIpn rejected) { result = rejected.response(); rejectedContext = rejected.context(); }
        catch (RuntimeException exception) { result = new VnpayIpnResponse("99", "Payment processing unavailable"); }
        if (!"00".equals(result.RspCode()) && !"02".equals(result.RspCode())) {
            try {
                // Chỉ dữ liệu có kiểu/định dạng đã kiểm tra, không log raw query/hash/URL/exception message.
                var logger = LoggerFactory.getLogger(VnpayIpnService.class);
                if (rejectedContext != null) logger.warn("event=VNPAY_RECONCILIATION reference={} source={} transaction={} gatewayAmount={} responseCode={} transactionStatus={} providerPayDate={} receivedAt={} reason={}",
                        rejectedContext.reference(), rejectedContext.source(), rejectedContext.transaction(), rejectedContext.gatewayAmount(), rejectedContext.responseCode(),
                        rejectedContext.transactionStatus(), rejectedContext.payDate(), rejectedContext.receivedAt(), result.Message());
                else if (verified == null) logger.warn("event=VNPAY_IPN_REJECTED code={} reason={} receivedAt={}", result.RspCode(), result.Message(), receivedAt);
                else logger.warn("event=VNPAY_RECONCILIATION purpose={} orderId={} source={} transaction={} amount={} responseCode={} transactionStatus={} paidAt={} receivedAt={} reason={}",
                        verified.purpose(), verified.orderId(), verified.source(), verified.transaction(), verified.amount(), verified.responseCode(),
                        verified.transactionStatus(), verified.paidAt(), verified.receivedAt(), result.Message());
            } catch (RuntimeException ignored) { /* Không đổi kết quả transaction vì lỗi log. */ }
        }
        return result;
    }
}
