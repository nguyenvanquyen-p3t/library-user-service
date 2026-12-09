package com.library.userservice.membership;

import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.membership.purchase", name = "expiration-enabled",
        havingValue = "true", matchIfMissing = true)
public class MembershipPurchaseExpiryJob {
    private final MembershipPurchaseService service;

    public MembershipPurchaseExpiryJob(MembershipPurchaseService service) {
        this.service = service;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void run() {
        try {
            service.expire();
        } catch (RuntimeException exception) {
            LoggerFactory.getLogger(MembershipPurchaseExpiryJob.class)
                    .error("event=MEMBERSHIP_PURCHASE_EXPIRATION_FAILED type={}", exception.getClass().getName());
        }
    }
}
