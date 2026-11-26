package com.novabank.fraud.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.novabank.fraud.config.FraudProperties;
import com.novabank.fraud.domain.Evaluation;
import com.novabank.fraud.domain.FraudDecision;
import com.novabank.fraud.web.dto.EvaluationDtos.EvaluationRequest;

/**
 * Stateless, explainable rule engine. Wallet Core supplies velocity/context signals so this
 * service stays fast and side-effect free. Unknown signals default to the safe side.
 */
@Service
public class FraudRuleEngine {

    private final FraudProperties properties;

    public FraudRuleEngine(FraudProperties properties) {
        this.properties = properties;
    }

    public Evaluation evaluate(EvaluationRequest request) {
        List<Evaluation.Reason> reasons = new ArrayList<>();
        boolean blocked = false;

        if (properties.blockedUserIds().contains(request.recipientUserId().toString())
                || properties.blockedPhones().contains(request.recipientPhone())) {
            reasons.add(new Evaluation.Reason("blocked_recipient",
                    "Recipient is on the fraud blocklist", 100));
            blocked = true;
        }
        if (!"ACTIVE".equalsIgnoreCase(request.recipientStatus())) {
            reasons.add(new Evaluation.Reason("recipient_not_active",
                    "Recipient account is not active", 100));
            blocked = true;
        }
        if (request.amount().compareTo(properties.blockAmountThreshold()) > 0) {
            reasons.add(new Evaluation.Reason("amount_above_block_limit",
                    "Amount exceeds the hard transfer limit", 100));
            blocked = true;
        }
        if (request.recentTransfers10m() >= properties.blockTransfersLast10Minutes()) {
            reasons.add(new Evaluation.Reason("velocity_exceeded",
                    "Too many transfers in the last 10 minutes", 80));
            blocked = true;
        }
        if (request.distinctRecipients24h() >= properties.blockDistinctRecipients24h()) {
            reasons.add(new Evaluation.Reason("fan_out_detected",
                    "Too many distinct recipients in the last 24 hours", 80));
            blocked = true;
        }

        if (blocked) {
            return build(FraudDecision.BLOCK, 100, reasons, request);
        }

        int score = 5;
        if (request.amount().compareTo(properties.flagAmountThreshold()) > 0) {
            reasons.add(new Evaluation.Reason("high_amount",
                    "Amount above the manual-review threshold", 40));
            score += 40;
        }
        if (request.newRecipient()
                && request.amount().compareTo(properties.newRecipientFlagAmount()) > 0) {
            reasons.add(new Evaluation.Reason("new_recipient_high_amount",
                    "High-value transfer to a first-time recipient", 25));
            score += 25;
        }
        if (request.accountAgeDays() < properties.newAccountDays()
                && request.amount().compareTo(properties.newAccountFlagAmount()) > 0) {
            reasons.add(new Evaluation.Reason("new_account_high_amount",
                    "High-value transfer from a new account", 20));
            score += 20;
        }
        if (isNight() && request.amount().compareTo(properties.nightFlagAmount()) > 0) {
            reasons.add(new Evaluation.Reason("unusual_hour",
                    "Large transfer during unusual hours", 15));
            score += 15;
        }

        return build(reasons.isEmpty() ? FraudDecision.PASS : FraudDecision.FLAG,
                Math.min(score, 95), reasons, request);
    }

    private boolean isNight() {
        int hour = ZonedDateTime.now(properties.zone()).getHour();
        int start = properties.nightStartHour();
        int end = properties.nightEndHour();
        return start > end ? (hour >= start || hour < end) : (hour >= start && hour < end);
    }

    private static Evaluation build(FraudDecision decision, int score, List<Evaluation.Reason> reasons,
                                    EvaluationRequest request) {
        return new Evaluation(
                UUID.randomUUID(),
                decision,
                score,
                List.copyOf(reasons),
                request.senderUserId(),
                request.recipientUserId(),
                request.amount(),
                request.currency(),
                Instant.now());
    }

    public BigDecimal blockAmountThreshold() {
        return properties.blockAmountThreshold();
    }
}
