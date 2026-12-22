package com.library.userservice.internal.service;

import com.library.userservice.internal.dto.MembershipUpdateResult;
import com.library.userservice.security.InternalService;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class UserMembershipAudit {
    private final JsonMapper mapper;
    public UserMembershipAudit(JsonMapper mapper) { this.mapper = mapper; }

    public void record(InternalService caller, UUID requestId, int actorId, MembershipUpdateResult before,
            MembershipUpdateResult after, String reason, Instant at) {
        LoggerFactory.getLogger(UserMembershipAudit.class).info(
                "event=USER_MEMBERSHIP_UPDATED service={} serviceAuthenticated=true actor={} target={} beforeTier={} beforeVipExpiredAt={} afterTier={} afterVipExpiredAt={} reason={} at={} requestId={}",
                caller, actorId, after.id(), before.membershipTier(), before.vipExpiredAt(), after.membershipTier(),
                after.vipExpiredAt(), mapper.writeValueAsString(reason), at, requestId);
    }
}
