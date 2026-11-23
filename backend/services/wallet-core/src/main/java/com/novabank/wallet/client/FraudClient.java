package com.novabank.wallet.client;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.error.ApiException;

@Component
public class FraudClient {

    private static final Logger log = LoggerFactory.getLogger(FraudClient.class);

    private final RestClient restClient;

    public FraudClient(RestClient.Builder builder, WalletProperties properties) {
        this.restClient = builder
                .baseUrl(properties.fraudBaseUrl())
                .defaultHeader("X-Internal-Token", properties.internalToken())
                .build();
    }

    public FraudEvaluation evaluate(EvaluationRequest request) {
        try {
            FraudEvaluation evaluation = restClient.post()
                    .uri("/internal/v1/evaluations")
                    .body(request)
                    .retrieve()
                    .body(FraudEvaluation.class);
            if (evaluation == null || evaluation.decision() == null) {
                throw ApiException.unavailable("fraud_unavailable", "Fraud service returned no decision");
            }
            return evaluation;
        } catch (RestClientException e) {
            log.warn("Fraud evaluation failed: {}", e.getMessage());
            throw ApiException.unavailable("fraud_unavailable", "Fraud service is unavailable");
        }
    }

    public record EvaluationRequest(
            UUID senderUserId,
            String senderPhone,
            UUID recipientUserId,
            String recipientPhone,
            String recipientStatus,
            BigDecimal amount,
            String currency,
            String senderTier,
            int recentTransfers10m,
            int distinctRecipients24h,
            long accountAgeDays,
            boolean newRecipient
    ) {
    }

    public record FraudEvaluation(
            UUID evaluationId,
            String decision,
            int score,
            List<Reason> reasons
    ) {
    }

    public record Reason(String code, String description, int weight) {
    }
}
