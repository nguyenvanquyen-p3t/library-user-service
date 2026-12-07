package com.library.userservice.wallet.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.wallet.top-up")
public record WalletTopUpProperties(String merchantCode, String hashSecret, String returnUrl,
        @DefaultValue("5000") long minAmount, @DefaultValue("5000000") long maxAmount) {
    @Override public String toString() { return "WalletTopUpProperties[REDACTED]"; }
}
