package com.library.userservice.session;

import com.library.userservice.session.persistence.SessionCleanupRepository;
import com.library.userservice.session.persistence.SessionCleanupRepository.Batch;
import com.library.userservice.session.persistence.SessionCleanupRepository.Cursor;
import com.library.userservice.session.service.SessionCleanupJob;
import com.library.userservice.session.service.SessionCleanupService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.support.CronExpression;

import static com.library.userservice.session.persistence.SessionCleanupRepository.Phase.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class SessionCleanupJobTests {
    private final SessionCleanupRepository repository = mock(SessionCleanupRepository.class);
    private final SessionCleanupService service = new SessionCleanupService(repository, 100);
    private final Clock clock = mock(Clock.class);
    private final Instant now = Instant.parse("2026-12-12T01:00:00Z");
    private final Instant tokens = now.minus(Duration.ofDays(7));
    private final Instant sessions = now.minus(Duration.ofDays(30));

    @Test void defaultScheduleRunsAtThreeInVietnamEveryDay() {
        var yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        var config = yaml.getObject();
        assertThat(config.getProperty("app.session.cleanup.enabled")).isEqualTo("true");
        assertThat(config.getProperty("app.session.cleanup.batch-size")).isEqualTo("100");
        var cron = CronExpression.parse(config.getProperty("app.session.cleanup.cron"));
        var zone = ZoneId.of(config.getProperty("app.session.cleanup.zone"));
        assertThat(zone.getId()).isEqualTo("Asia/Ho_Chi_Minh");
        var first = cron.next(Instant.parse("2026-12-11T19:59:59Z").atZone(zone));
        assertThat(first.toInstant()).isEqualTo(Instant.parse("2026-12-11T20:00:00Z"));
        assertThat(cron.next(first)).isEqualTo(first.plusDays(1));
    }

    @Test void usesOneInstantAndAdvancesPastLockedRowsBeforeStartingSessions(CapturedOutput output) {
        when(clock.instant()).thenReturn(now.plusNanos(999));
        var first = new Cursor(1, UUID.randomUUID());
        var second = new Cursor(2, UUID.randomUUID());
        when(repository.deleteBatch(REFRESH_TOKENS, tokens, null, 100)).thenReturn(new Batch(first, 0));
        when(repository.deleteBatch(REFRESH_TOKENS, tokens, first, 100)).thenReturn(new Batch(second, 135));
        when(repository.deleteBatch(REFRESH_TOKENS, tokens, second, 100)).thenReturn(new Batch(null, 0));
        when(repository.deleteBatch(SESSIONS, sessions, null, 100)).thenReturn(new Batch(second, 3));
        when(repository.deleteBatch(SESSIONS, sessions, second, 100)).thenReturn(new Batch(null, 0));

        new SessionCleanupJob(service, clock).run();

        verify(clock).instant();
        var order = inOrder(repository);
        order.verify(repository).deleteBatch(REFRESH_TOKENS, tokens, second, 100);
        order.verify(repository).deleteBatch(SESSIONS, sessions, null, 100);
        assertThat(output.getAll()).contains("SESSION_CLEANUP_COMPLETED deletedRefreshTokens=135 deletedSessions=3 durationMs=");
    }

    @Test void stopsOnFailureAndOnlyLogsCommittedTotalsAndExceptionType(CapturedOutput output) {
        when(clock.instant()).thenReturn(now);
        var cursor = new Cursor(1, UUID.randomUUID());
        when(repository.deleteBatch(REFRESH_TOKENS, tokens, null, 100)).thenReturn(new Batch(cursor, 7));
        when(repository.deleteBatch(REFRESH_TOKENS, tokens, cursor, 100))
                .thenThrow(new IllegalStateException("sensitive-details"));

        new SessionCleanupJob(service, clock).run();

        verify(repository, never()).deleteBatch(eq(SESSIONS), any(), any(), anyInt());
        assertThat(output.getAll()).contains("SESSION_CLEANUP_FAILED phase=REFRESH_TOKENS deletedRefreshTokens=7 deletedSessions=0",
                "type=java.lang.IllegalStateException").doesNotContain("sensitive-details", "SESSION_CLEANUP_COMPLETED");
    }

    @Test void validatesBatchSizeAndRespectsEnabledFlag() {
        for (int invalid : new int[]{0, -1, 101})
            assertThatIllegalArgumentException().isThrownBy(() -> new SessionCleanupService(repository, invalid));
        var runner = new ApplicationContextRunner().withBean(Clock.class, Clock::systemUTC)
                .withBean(SessionCleanupService.class, () -> service).withUserConfiguration(SessionCleanupJob.class);
        runner.withPropertyValues("app.session.cleanup.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(SessionCleanupJob.class));
        runner.withPropertyValues("app.session.cleanup.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(SessionCleanupJob.class));
    }
}
