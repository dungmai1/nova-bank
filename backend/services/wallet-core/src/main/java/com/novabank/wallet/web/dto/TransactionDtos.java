package com.novabank.wallet.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class TransactionDtos {

    private TransactionDtos() {
    }

    /**
     * The other side of a ledger entry. {@code userId} is null and {@code phone} empty for
     * entries that have no transfer (deposits, opening balances).
     */
    public record Counterparty(UUID userId, String name, String phone) {
    }

    public record TransactionItem(
            String id,
            UUID transferId,
            String reference,
            String type,
            String direction,
            Counterparty counterparty,
            BigDecimal amount,
            String currency,
            BigDecimal balanceAfter,
            String status,
            boolean flagged,
            String note,
            String description,
            Instant createdAt,
            Instant completedAt
    ) {
    }

    public record Totals(BigDecimal incoming, BigDecimal outgoing, long count) {
    }

    public record TransactionListResponse(
            List<TransactionItem> items,
            int count,
            String nextCursor,
            Totals totals,
            BigDecimal openingBalance,
            BigDecimal closingBalance
    ) {
    }
}
