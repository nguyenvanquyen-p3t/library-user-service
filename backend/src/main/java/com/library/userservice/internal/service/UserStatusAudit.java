package com.library.userservice.internal.service;

import com.library.userservice.user.persistence.UserStatus;
import com.library.userservice.security.InternalService;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class UserStatusAudit {
    public void record(InternalService caller, UUID requestId, int actorId, int targetId, UserStatus before, UserStatus after, Instant at) {
        LoggerFactory.getLogger(UserStatusAudit.class).info(
                "event=USER_STATUS_UPDATED service={} serviceAuthenticated=true actor={} target={} before={} after={} at={} requestId={}",
                caller, actorId, targetId, before, after, at, requestId);
    }
}
