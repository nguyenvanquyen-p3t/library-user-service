package com.library.userservice.wallet;

import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.ApplicationException;
import com.library.userservice.security.UserPrincipal;
import com.library.userservice.session.persistence.UserSession;
import com.library.userservice.session.persistence.UserSessionRepository;
import com.library.userservice.user.persistence.User;
import com.library.userservice.user.persistence.UserRepository;
import com.library.userservice.user.persistence.UserStatus;
import com.library.userservice.wallet.payment.VnpaySandboxAdapter;
import com.library.userservice.wallet.payment.WalletTopUpProperties;
import com.library.userservice.wallet.persistence.WalletTopUpRepository;
import com.library.userservice.wallet.persistence.VnpayPaymentRepository;
import com.library.userservice.membership.MembershipPurchaseService;
import com.library.userservice.wallet.service.VnpayIpnService;
import com.library.userservice.wallet.service.WalletTopUpExpiryJob;
import com.library.userservice.wallet.service.WalletTopUpService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class WalletTopUpServiceTests {
    final WalletTopUpRepository repository = mock(WalletTopUpRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final UserSessionRepository sessions = mock(UserSessionRepository.class);
    final Instant now = Instant.parse("2026-12-07T03:00:00.999999Z");
    final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    final VnpaySandboxAdapter adapter = new VnpaySandboxAdapter(new WalletTopUpProperties("", "", "", 5000, 5000000));
    final WalletTopUpService service = new WalletTopUpService(repository, users, sessions, adapter, clock, mock(VnpayPaymentRepository.class));
    final UserPrincipal principal = new UserPrincipal(3, UUID.randomUUID(), List.of("READER"));

    @BeforeEach void setup() {
        var user = new User(); user.setStatus(UserStatus.ACTIVE);
        var session = new UserSession(); session.setUserId(3); session.setExpiresAt(now.plusSeconds(1000));
        when(users.findByIdForUpdate(3)).thenReturn(Optional.of(user));
        when(sessions.findById(principal.sessionId())).thenReturn(Optional.of(session));
        when(repository.walletExists(3)).thenReturn(true);
    }

    @Test void replaysPersistedRequestDespiteMissingConfigurationAndChangedLimits() {
        UUID id = UUID.randomUUID(), key = UUID.randomUUID();
        var row = new WalletTopUpRepository.TopUp(id, 3, 1, "PENDING", "VNPAY:SANDBOX:TESTCODE", null,
                now.minusSeconds(1000), now.minusSeconds(100), "private-payment-url", null);
        when(repository.findByKey(3, key)).thenReturn(Optional.of(row));
        var replay = service.create(principal, 1, key, "127.0.0.1");
        assertThat(replay.created()).isFalse(); assertThat(replay.data().topUpId()).isEqualTo(id);
        assertThat(replay.data().status()).isEqualTo("EXPIRED"); assertThat(replay.data().payment()).isNull();
        when(repository.findOwned(3, id)).thenReturn(Optional.of(row));
        assertThat(service.get(principal, id).status()).isEqualTo("EXPIRED");
        verify(repository, never()).insert(any(), anyInt(), anyLong(), any(), anyString(), any(), any(), anyString());
    }

    @Test void missingConfigurationBlocksOnlyNewRequestsWithoutWriting() {
        when(repository.findByKey(anyInt(), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(principal, 50000, UUID.randomUUID(), "127.0.0.1"))
                .isInstanceOfSatisfying(ApplicationException.class, error -> assertThat(error.code()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
        verify(repository, never()).insert(any(), anyInt(), anyLong(), any(), anyString(), any(), any(), anyString());
    }

    @Test void sessionCheckUsesFullPrecisionBeforeTruncatingCreationTime() {
        var session = sessions.findById(principal.sessionId()).orElseThrow();
        session.setExpiresAt(now.minusNanos(1));
        assertThatThrownBy(() -> service.create(principal, 50000, UUID.randomUUID(), "127.0.0.1"))
                .isInstanceOfSatisfying(ApplicationException.class, error -> assertThat(error.code()).isEqualTo(ErrorCode.SESSION_INACTIVE));
        verifyNoInteractions(repository);
    }

    @Test void ipnOrchestratorDoesNotAcknowledgeTransactionOpenOrCommitFailure() {
        var payment = mock(VnpaySandboxAdapter.class); var transactional = mock(WalletTopUpService.class);
        var verified = new VnpaySandboxAdapter.VerifiedIpn(VnpaySandboxAdapter.Purpose.WT, UUID.randomUUID(), "VNPAY:SANDBOX:TESTCODE", "123", 50000,
                "00", "00", "SUCCEEDED", now, now);
        when(payment.verify("private-query", now)).thenReturn(verified);
        when(transactional.apply(verified)).thenThrow(new org.springframework.transaction.CannotCreateTransactionException("private-error"));
        assertThat(new VnpayIpnService(payment, transactional, mock(MembershipPurchaseService.class)).receive("private-query", now).RspCode()).isEqualTo("99");
    }

    @Test void expiryJobSurvivesOneFailureAndInvokesServiceAgain() {
        var transactional = mock(WalletTopUpService.class);
        when(transactional.expire()).thenThrow(new IllegalStateException("private-error")).thenReturn(1);
        var job = new WalletTopUpExpiryJob(transactional); job.run(); job.run();
        verify(transactional, times(2)).expire();
    }

    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void rejectedSignedEvidenceRetainsSafeReferencesWithoutLoggingQueryOrSignature(org.springframework.boot.test.system.CapturedOutput output) {
        var real = new VnpaySandboxAdapter(new WalletTopUpProperties("TESTCODE", VnpayTestSupport.SECRET, VnpayTestSupport.RETURN, 5000, 5000000));
        var id = UUID.randomUUID();
        String query = VnpayTestSupport.signed(VnpayTestSupport.fields(id, now.plusSeconds(10), "123", 50000));
        var transactional = mock(WalletTopUpService.class);
        assertThat(new VnpayIpnService(real, transactional, mock(MembershipPurchaseService.class)).receive(query, now).RspCode()).isEqualTo("99");
        assertThat(output.getOut()).contains("reference=" + VnpaySandboxAdapter.Purpose.WT.reference(id), "gatewayAmount=5000000", "providerPayDate=")
                .doesNotContain(query, VnpayTestSupport.SECRET, "vnp_SecureHash=", VnpayTestSupport.RETURN);
        verifyNoInteractions(transactional);
    }
}
