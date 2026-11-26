package com.novabank.fraud.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.novabank.fraud.domain.Evaluation;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class EvaluationDtos {

    private EvaluationDtos() {
    }

    public record EvaluationRequest(
            @NotNull UUID senderUserId,
            @NotBlank @Pattern(regexp = "^(0[0-9]{9}|\\+84[0-9]{9})$") String senderPhone,
            @NotNull UUID recipientUserId,
            @NotBlank @Pattern(regexp = "^(0[0-9]{9}|\\+84[0-9]{9})$") String recipientPhone,
            @NotBlank String recipientStatus,
            @NotNull
            @DecimalMin(value = "0.01")
            @Digits(integer = 17, fraction = 2)
            BigDecimal amount,
            @NotBlank @Size(min = 3, max = 3) String currency,
            String senderTier,
            @PositiveOrZero @Min(0) int recentTransfers10m,
            @PositiveOrZero @Min(0) int distinctRecipients24h,
            @PositiveOrZero @Min(0) long accountAgeDays,
            boolean newRecipient
    ) {
    }

    public record EvaluationResponse(
            UUID evaluationId,
            String decision,
            int score,
            List<ReasonView> reasons,
            Instant evaluatedAt
    ) {
        public static EvaluationResponse from(Evaluation evaluation) {
            return new EvaluationResponse(
                    evaluation.evaluationId(),
                    evaluation.decision().name(),
                    evaluation.score(),
                    evaluation.reasons().stream()
                            .map(r -> new ReasonView(r.code(), r.description(), r.weight()))
                            .toList(),
                    evaluation.evaluatedAt());
        }
    }

    public record ReasonView(String code, String description, int weight) {
    }

    public record RulesView(
            String blockAmountThreshold,
            String flagAmountThreshold,
            String newRecipientFlagAmount,
            String nightFlagAmount,
            String newAccountFlagAmount,
            int newAccountDays,
            int blockTransfersLast10Minutes,
            int blockDistinctRecipients24h,
            int nightStartHour,
            int nightEndHour,
            String zone
    ) {
    }
}
