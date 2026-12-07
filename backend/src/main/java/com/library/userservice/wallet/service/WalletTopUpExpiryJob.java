package com.library.userservice.wallet.service;

import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.wallet.top-up", name = "expiration-enabled", havingValue = "true", matchIfMissing = true)
public class WalletTopUpExpiryJob {
    private final WalletTopUpService service;
    public WalletTopUpExpiryJob(WalletTopUpService service) { this.service = service; }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void run() {
        try { service.expire(); }
        catch (RuntimeException exception) {
            LoggerFactory.getLogger(WalletTopUpExpiryJob.class).error("event=WALLET_TOP_UP_EXPIRATION_FAILED type={}", exception.getClass().getName());
        }
    }
}
