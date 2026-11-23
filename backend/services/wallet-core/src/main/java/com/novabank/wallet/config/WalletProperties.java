package com.novabank.wallet.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nova.wallet")
public record WalletProperties(
        String internalToken,
        String gatewayToken,
        String identityBaseUrl,
        String fraudBaseUrl,
        String currency,
        BigDecimal highValueThreshold,
        BigDecimal maxTransferAmount,
        boolean fraudFailOpen,
        boolean demoSeed,
        String kafkaTopic
) {
    public WalletProperties {
        if (internalToken == null) {
            internalToken = "dev-internal-token";
        }
        if (gatewayToken == null) {
            gatewayToken = "dev-gateway-token";
        }
        if (currency == null) {
            currency = "VND";
        }
        if (highValueThreshold == null) {
            highValueThreshold = new BigDecimal("50000000");
        }
        if (maxTransferAmount == null) {
            maxTransferAmount = new BigDecimal("500000000");
        }
        if (kafkaTopic == null) {
            kafkaTopic = "wallet.transfer-completed.v1";
        }
    }
}
