package com.library.userservice.internal;

import com.library.userservice.internal.dto.InternalUserPage;
import com.library.userservice.internal.service.InternalUserListService;
import com.library.userservice.user.persistence.InternalUserListRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class InternalUserListServiceTests {
    private final InternalUserListRepository users = mock(InternalUserListRepository.class);
    private final Clock clock = mock(Clock.class);
    private final InternalUserListService service = new InternalUserListService(users, clock);
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Test void trimsOnlyEdgesAndUsesOneInstantForCountAndPage() {
        when(clock.instant()).thenReturn(NOW);
        when(users.count("Văn  An", "VIP", NOW)).thenReturn(21L);
        var result = service.list("  Văn  An\u2003", "VIP", 1, 20);
        assertThat(result.totalElements()).isEqualTo(21);
        verify(users).findPage("Văn  An", "VIP", NOW, 20, 20L);
        verify(clock).instant();
    }

    @Test void blankKeywordKeepsTierAndLargeOffsetDoesNotWrapAround() {
        when(clock.instant()).thenReturn(NOW);
        when(users.count(null, "FREE", NOW)).thenReturn(3L);
        assertThat(service.list("  \t", "FREE", Integer.MAX_VALUE, 100))
                .isEqualTo(new InternalUserPage(List.of(), Integer.MAX_VALUE, 100, 3L));
        verify(users).count(null, "FREE", NOW);
        verifyNoMoreInteractions(users);
    }
}
