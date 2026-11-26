package com.novabank.fraud.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record Evaluation(
        UUID evaluationId,
        FraudDecision decision,
        int score,
        List<Reason> reasons,
        UUID senderUserId,
        UUID recipientUserId,
        BigDecimal amount,
        String currency,
        Instant evaluatedAt
) {

    public record Reason(String code, String description, int weight) {
    }
}
