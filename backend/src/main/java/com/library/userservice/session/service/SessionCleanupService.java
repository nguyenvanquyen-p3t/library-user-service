package com.library.userservice.session.service;

import com.library.userservice.session.persistence.SessionCleanupRepository;
import com.library.userservice.session.persistence.SessionCleanupRepository.Batch;
import com.library.userservice.session.persistence.SessionCleanupRepository.Cursor;
import com.library.userservice.session.persistence.SessionCleanupRepository.Phase;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionCleanupService {
    private static final Duration TOKEN_RETENTION = Duration.ofDays(7);
    private static final Duration SESSION_RETENTION = Duration.ofDays(30);

    private final SessionCleanupRepository repository;
    private final int batchSize;

    public SessionCleanupService(SessionCleanupRepository repository,
            @Value("${app.session.cleanup.batch-size}") int batchSize) {
        if (batchSize < 1 || batchSize > 100)
            throw new IllegalArgumentException("app.session.cleanup.batch-size phải từ 1 đến 100");
        this.repository = repository;
        this.batchSize = batchSize;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRES_NEW)
    public Batch cleanBatch(Phase phase, Instant now, Cursor after) {
        var retention = phase == Phase.REFRESH_TOKENS ? TOKEN_RETENTION : SESSION_RETENTION;
        // TIMESTAMPTZ lưu tới microsecond. Tránh làm tròn lên khi chưa đủ thời hạn.
        var cutoff = now.minus(retention).truncatedTo(ChronoUnit.MICROS);
        return repository.deleteBatch(phase, cutoff, after, batchSize);
    }
}
