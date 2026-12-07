package com.library.userservice.config;

import com.library.userservice.wallet.payment.WalletTopUpProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WalletTopUpProperties.class)
@EnableScheduling
public class WalletTopUpConfiguration {}
