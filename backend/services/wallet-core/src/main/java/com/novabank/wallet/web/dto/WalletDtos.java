package com.novabank.wallet.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WalletDtos {

    private WalletDtos() {
    }

    public record WalletView(
            UUID id,
            String name,
            String type,
            String currency,
            BigDecimal balance,
            String status,
            Instant createdAt
    ) {
    }

    public record WalletsResponse(
            List<WalletView> items,
            BigDecimal totalBalance,
            int accountCount,
            String currency
    ) {
    }

    public record InternalWalletView(
            UUID id,
            UUID userId,
            String type,
            String currency,
            BigDecimal balance,
            String status
    ) {
    }

    public record CreditRequest(
            @jakarta.validation.constraints.NotNull
            @jakarta.validation.constraints.DecimalMin("0.01")
            @jakarta.validation.constraints.Digits(integer = 17, fraction = 2)
            BigDecimal amount,
            @jakarta.validation.constraints.Size(max = 255) String note
    ) {
    }
}
