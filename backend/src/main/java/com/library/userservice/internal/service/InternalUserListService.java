package com.library.userservice.internal.service;

import com.library.userservice.internal.dto.InternalUserPage;
import com.library.userservice.user.persistence.InternalUserListRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InternalUserListService {
    private final InternalUserListRepository users;
    private final Clock clock;

    public InternalUserListService(InternalUserListRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InternalUserPage list(String keyword, String membershipTier, int page, int size) {
        String term = keyword == null || keyword.isBlank() ? null : keyword.strip();
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        long total = users.count(term, membershipTier, now);
        long offset = (long) page * size;
        var items = offset >= total ? List.<InternalUserPage.Item>of()
                : users.findPage(term, membershipTier, now, size, offset);
        return new InternalUserPage(items, page, size, total);
    }
}
