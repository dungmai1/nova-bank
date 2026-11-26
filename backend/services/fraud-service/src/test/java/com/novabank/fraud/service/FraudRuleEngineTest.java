package com.novabank.fraud.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.novabank.fraud.config.FraudProperties;
import com.novabank.fraud.domain.FraudDecision;
import com.novabank.fraud.web.dto.EvaluationDtos.EvaluationRequest;

class FraudRuleEngineTest {

    private final FraudProperties properties = new FraudProperties(
            "test-token",
            new BigDecimal("200000000"),
            new BigDecimal("50000000"),
            new BigDecimal("20000000"),
            new BigDecimal("30000000"),
            new BigDecimal("10000000"),
            7,
            5,
            5,
            0,
            24,
            ZoneId.of("Asia/Ho_Chi_Minh"),
            List.of("0999999999"),
            List.of());

    private final FraudRuleEngine engine = new FraudRuleEngine(properties);

    @Test
    void passes_a_small_transfer_to_an_active_recipient() {
        var evaluation = engine.evaluate(request("5000000", "ACTIVE", "0901000002", 1, 1, false, 365));

        assertThat(evaluation.decision()).isEqualTo(FraudDecision.PASS);
        assertThat(evaluation.reasons()).isEmpty();
        assertThat(evaluation.score()).isEqualTo(5);
    }

    @Test
    void flags_a_high_value_transfer() {
        var evaluation = engine.evaluate(request("60000000", "ACTIVE", "0901000002", 1, 1, false, 365));

        assertThat(evaluation.decision()).isEqualTo(FraudDecision.FLAG);
        assertThat(evaluation.reasons()).extracting("code").contains("high_amount");
    }

    @Test
    void blocks_an_amount_above_the_hard_limit() {
        var evaluation = engine.evaluate(request("250000000", "ACTIVE", "0901000002", 1, 1, false, 365));

        assertThat(evaluation.decision()).isEqualTo(FraudDecision.BLOCK);
        assertThat(evaluation.reasons()).extracting("code").contains("amount_above_block_limit");
    }

    @Test
    void blocks_an_inactive_recipient() {
        var evaluation = engine.evaluate(request("5000000", "SUSPENDED", "0901000002", 1, 1, false, 365));

        assertThat(evaluation.decision()).isEqualTo(FraudDecision.BLOCK);
        assertThat(evaluation.reasons()).extracting("code").contains("recipient_not_active");
    }

    @Test
    void blocks_a_blocklisted_phone() {
        var evaluation = engine.evaluate(request("5000000", "ACTIVE", "0999999999", 1, 1, false, 365));

        assertThat(evaluation.decision()).isEqualTo(FraudDecision.BLOCK);
        assertThat(evaluation.reasons()).extracting("code").contains("blocked_recipient");
    }

    @Test
    void blocks_velocity_abuse() {
        var evaluation = engine.evaluate(request("5000000", "ACTIVE", "0901000002", 5, 1, false, 365));

        assertThat(evaluation.decision()).isEqualTo(FraudDecision.BLOCK);
        assertThat(evaluation.reasons()).extracting("code").contains("velocity_exceeded");
    }

    @Test
    void flags_a_new_recipient_with_a_high_amount() {
        var evaluation = engine.evaluate(request("25000000", "ACTIVE", "0901000002", 1, 1, true, 365));

        assertThat(evaluation.decision()).isEqualTo(FraudDecision.FLAG);
        assertThat(evaluation.reasons()).extracting("code").contains("new_recipient_high_amount");
    }

    @Test
    void flags_a_new_account_with_a_high_amount() {
        var evaluation = engine.evaluate(request("15000000", "ACTIVE", "0901000002", 1, 1, false, 2));

        assertThat(evaluation.decision()).isEqualTo(FraudDecision.FLAG);
        assertThat(evaluation.reasons()).extracting("code").contains("new_account_high_amount");
    }

    private EvaluationRequest request(String amount, String recipientStatus, String recipientPhone,
                                      int recentTransfers, int distinctRecipients, boolean newRecipient,
                                      long accountAgeDays) {
        return new EvaluationRequest(
                UUID.fromString("11111111-1111-4111-8111-000000000001"),
                "0901000001",
                UUID.fromString("11111111-1111-4111-8111-000000000002"),
                recipientPhone,
                recipientStatus,
                new BigDecimal(amount),
                "VND",
                "GOLD",
                recentTransfers,
                distinctRecipients,
                accountAgeDays,
                newRecipient);
    }
}
