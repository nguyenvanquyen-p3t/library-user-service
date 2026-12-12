package com.library.userservice.session.service;

import com.library.userservice.session.persistence.SessionCleanupRepository.Cursor;
import com.library.userservice.session.persistence.SessionCleanupRepository.Phase;
import java.time.Clock;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.session.cleanup", name = "enabled", havingValue = "true")
public class SessionCleanupJob {
    private static final Logger log = LoggerFactory.getLogger(SessionCleanupJob.class);
    private final SessionCleanupService service;
    private final Clock clock;

    public SessionCleanupJob(SessionCleanupService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.session.cleanup.cron}", zone = "${app.session.cleanup.zone}")
    public void run() {
        long start = System.nanoTime();
        long tokens = 0, sessions = 0;
        var now = clock.instant();
        for (var phase : Phase.values()) {
            Cursor after = null;
            try {
                do {
                    var batch = service.cleanBatch(phase, now, after);
                    if (phase == Phase.REFRESH_TOKENS) tokens += batch.deleted();
                    else sessions += batch.deleted();
                    after = batch.next();
                } while (after != null);
            } catch (RuntimeException exception) {
                log.error("event=SESSION_CLEANUP_FAILED phase={} deletedRefreshTokens={} deletedSessions={} durationMs={} type={}",
                        phase, tokens, sessions, elapsed(start), exception.getClass().getName());
                return;
            }
        }
        log.info("event=SESSION_CLEANUP_COMPLETED deletedRefreshTokens={} deletedSessions={} durationMs={}",
                tokens, sessions, elapsed(start));
    }

    private static long elapsed(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
