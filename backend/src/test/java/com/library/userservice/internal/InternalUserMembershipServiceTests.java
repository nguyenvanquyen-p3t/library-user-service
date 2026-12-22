package com.library.userservice.internal;

import com.library.userservice.security.InternalService;
import com.library.userservice.common.api.ErrorCode;
import com.library.userservice.common.exception.*;
import com.library.userservice.internal.dto.*;
import com.library.userservice.internal.dto.MembershipUpdateRequest.Tier;
import com.library.userservice.internal.service.*;
import com.library.userservice.security.*;
import com.library.userservice.user.persistence.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class InternalUserMembershipServiceTests {
    final UserRepository users = mock(UserRepository.class);
    final RoleRepository roles = mock(RoleRepository.class);
    final UserMembershipRepository memberships = mock(UserMembershipRepository.class);
    final AdminActorAuthenticator actors = mock(AdminActorAuthenticator.class);
    final UserMembershipAudit audit = mock(UserMembershipAudit.class);
    final Clock clock = Clock.fixed(Instant.parse("2026-12-05T00:00:00Z"), ZoneOffset.UTC);
    final InternalUserMembershipService service = new InternalUserMembershipService(users, roles, memberships, actors, audit, clock);
    final AdminActor actor = new AdminActor(9, UUID.randomUUID(), "private-fixture");
    final User target = mock(User.class);
    final Instant expiry = Instant.parse("2026-12-31T00:00:00Z");

    @BeforeEach void setup() {
        TransactionSynchronizationManager.initSynchronization();
        when(users.findByIdForUpdate(3)).thenReturn(Optional.of(target));
        when(users.findByIdForUpdate(9)).thenReturn(Optional.of(mock(User.class)));
        when(target.getMembershipTier()).thenReturn("FREE");
        when(roles.findNamesByUserId(3)).thenReturn(List.of("READER"));
        when(memberships.update(anyInt(), anyString(), any())).thenAnswer(call ->
                new MembershipUpdateResult(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
    }
    @AfterEach void cleanup() { TransactionSynchronizationManager.clearSynchronization(); }

    @Test void locksInOrderRechecksActorAndAuditsOnlyAfterCommit() {
        var result = service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.VIP, expiry.toString(), "  Hỗ trợ  "));
        assertThat(result).isEqualTo(new MembershipUpdateResult(3, "VIP", expiry));
        var order = inOrder(users, actors, roles, memberships);
        order.verify(users).findByIdForUpdate(3); order.verify(users).findByIdForUpdate(9);
        order.verify(actors).authenticateAt(actor.accessToken(), clock.instant());
        order.verify(roles).findNamesByUserId(3); order.verify(memberships).update(3, "VIP", expiry);
        verify(users, never()).save(any()); verifyNoInteractions(audit);
        committed();
        verify(audit).record(eq(InternalService.ADMIN), any(), eq(9), eq(new MembershipUpdateResult(3, "FREE", null)), eq(result), eq("Hỗ trợ"), eq(clock.instant()));
    }

    @Test void freeRetainsExpiryAndIdenticalValuesSkipWritingButStillAudit() {
        when(target.getMembershipTier()).thenReturn("VIP"); when(target.getVipExpiredAt()).thenReturn(expiry);
        assertThat(service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.FREE, null, "Hạ hạng")))
                .isEqualTo(new MembershipUpdateResult(3, "FREE", expiry));
        verify(memberships).update(3, "FREE", expiry);
        reset(memberships);
        service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.VIP, "2026-12-31T07:00:00+07:00", "Không đổi"));
        verifyNoInteractions(memberships); committed(); verify(audit, times(2)).record(eq(InternalService.ADMIN), any(), anyInt(), any(), any(), anyString(), any());
    }

    @Test void selfWithReaderLocksOnceAndCanShortenVip() {
        when(users.findByIdForUpdate(9)).thenReturn(Optional.of(target));
        when(roles.findNamesByUserId(9)).thenReturn(List.of("ADMIN", "READER"));
        when(target.getMembershipTier()).thenReturn("VIP"); when(target.getVipExpiredAt()).thenReturn(expiry.plusSeconds(86400));
        service.updateMembership(InternalService.ADMIN, actor, 9, new MembershipUpdateRequest(Tier.VIP, expiry.toString(), "Sửa hạn"));
        verify(users).findByIdForUpdate(9); verify(memberships).update(9, "VIP", expiry);
    }

    @Test void actorErrorPrecedesTargetAndReaderChecks() {
        when(users.findByIdForUpdate(3)).thenReturn(Optional.empty());
        doThrow(new ApplicationException(ErrorCode.ADMIN_ACTOR_INVALID)).when(actors).authenticateAt(anyString(), any());
        assertError(ErrorCode.ADMIN_ACTOR_INVALID, () -> service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.FREE, null, "Lý do")));
        doReturn(actor).when(actors).authenticateAt(anyString(), any());
        assertError(ErrorCode.USER_NOT_FOUND, () -> service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.FREE, null, "Lý do")));
        when(users.findByIdForUpdate(3)).thenReturn(Optional.of(target)); when(roles.findNamesByUserId(3)).thenReturn(List.of("ADMIN"));
        assertError(ErrorCode.ACCESS_DENIED, () -> service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.FREE, null, "Lý do")));
        verifyNoInteractions(memberships, audit);
    }

    @Test void expiryMustBeFutureAfterMicrosecondNormalization() {
        for (String value : List.of(clock.instant().toString(), clock.instant().minusNanos(1).toString(), "2026-12-05T00:00:00.000000999Z")) {
            assertThatThrownBy(() -> service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.VIP, value, "Lý do")))
                    .isInstanceOfSatisfying(RequestValidationException.class, ex -> {
                        assertThat(ex.errors()).hasSize(1); assertThat(ex.errors().getFirst().code().name()).isEqualTo("OUT_OF_RANGE");
                    });
        }
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty(); verifyNoInteractions(memberships);
    }

    @Test void failedWriteNeverRegistersAuditAndAuditFailureDoesNotUndoSuccess() {
        when(memberships.update(anyInt(), anyString(), any())).thenThrow(new IllegalStateException("private-fixture"));
        assertThatThrownBy(() -> service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.VIP, expiry.toString(), "Lý do")))
                .isInstanceOf(IllegalStateException.class);
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
        service.updateMembership(InternalService.ADMIN, actor, 3, new MembershipUpdateRequest(Tier.FREE, null, "Không đổi"));
        doThrow(new IllegalStateException("private-fixture")).when(audit).record(eq(InternalService.ADMIN), any(), anyInt(), any(), any(), anyString(), any());
        assertThatCode(this::committed).doesNotThrowAnyException();
    }

    void committed() { TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit()); }
    void assertError(ErrorCode code, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApplicationException.class, ex -> assertThat(ex.code()).isEqualTo(code));
    }
}
