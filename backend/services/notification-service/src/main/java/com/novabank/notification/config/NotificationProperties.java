package com.novabank.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nova.notification")
public record NotificationProperties(
        String gatewayToken,
        String kafkaTopic,
        String consumerGroup
) {
    public NotificationProperties {
        if (gatewayToken == null) {
            gatewayToken = "dev-gateway-token";
        }
        if (kafkaTopic == null) {
            kafkaTopic = "wallet.transfer-completed.v1";
        }
        if (consumerGroup == null) {
            consumerGroup = "notification-service";
        }
    }
}
