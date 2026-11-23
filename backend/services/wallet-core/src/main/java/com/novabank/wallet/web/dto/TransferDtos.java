package com.novabank.wallet.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class TransferDtos {

    private TransferDtos() {
    }

    public record TransferRequest(
            @NotBlank
            @Pattern(regexp = "^(0[0-9]{9}|\\+84[0-9]{9})$", message = "recipientPhone must be a valid Vietnamese mobile number")
            String recipientPhone,
            @NotNull
            @DecimalMin(value = "0.01")
            @Digits(integer = 17, fraction = 2)
            BigDecimal amount,
            @Size(min = 3, max = 3) String currency,
            @Size(max = 255) String note
    ) {
    }

    public record Counterparty(UUID userId, String name, String phone) {
    }

    public record TransferResponse(
            UUID id,
            String reference,
            String direction,
            Counterparty counterparty,
            BigDecimal amount,
            String currency,
            String status,
            boolean flagged,
            String note,
            Instant createdAt,
            Instant completedAt,
            String transactionId
    ) {
    }

    public record TransferListResponse(List<TransferResponse> items, int count) {
    }
}
