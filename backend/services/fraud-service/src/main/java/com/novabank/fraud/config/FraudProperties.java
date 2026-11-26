package com.novabank.fraud.config;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nova.fraud")
public record FraudProperties(
        String internalToken,
        BigDecimal blockAmountThreshold,
        BigDecimal flagAmountThreshold,
        BigDecimal newRecipientFlagAmount,
        BigDecimal nightFlagAmount,
        BigDecimal newAccountFlagAmount,
        int newAccountDays,
        int blockTransfersLast10Minutes,
        int blockDistinctRecipients24h,
        int nightStartHour,
        int nightEndHour,
        ZoneId zone,
        List<String> blockedPhones,
        List<String> blockedUserIds
) {
    public FraudProperties {
        if (internalToken == null) {
            internalToken = "dev-internal-token";
        }
        if (blockAmountThreshold == null) {
            blockAmountThreshold = new BigDecimal("200000000");
        }
        if (flagAmountThreshold == null) {
            flagAmountThreshold = new BigDecimal("50000000");
        }
        if (newRecipientFlagAmount == null) {
            newRecipientFlagAmount = new BigDecimal("20000000");
        }
        if (nightFlagAmount == null) {
            nightFlagAmount = new BigDecimal("30000000");
        }
        if (newAccountFlagAmount == null) {
            newAccountFlagAmount = new BigDecimal("10000000");
        }
        if (newAccountDays <= 0) {
            newAccountDays = 7;
        }
        if (blockTransfersLast10Minutes <= 0) {
            blockTransfersLast10Minutes = 5;
        }
        if (blockDistinctRecipients24h <= 0) {
            blockDistinctRecipients24h = 5;
        }
        if (nightStartHour == 0 && nightEndHour == 0) {
            nightStartHour = 23;
            nightEndHour = 5;
        }
        if (zone == null) {
            zone = ZoneId.of("Asia/Ho_Chi_Minh");
        }
        if (blockedPhones == null) {
            blockedPhones = List.of();
        }
        if (blockedUserIds == null) {
            blockedUserIds = List.of();
        }
    }
}
