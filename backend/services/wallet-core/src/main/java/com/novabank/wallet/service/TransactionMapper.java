package com.novabank.wallet.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.novabank.wallet.domain.Direction;
import com.novabank.wallet.web.dto.TransactionDtos.Counterparty;
import com.novabank.wallet.web.dto.TransactionDtos.TransactionItem;

/**
 * Turns one ledger row into the customer-facing transaction item. Pure functions so the
 * deposit/transfer rules are testable without a database.
 *
 * <p>Every persisted transfer is COMPLETED (failed attempts are not stored), so the status
 * is synthesized as COMPLETED: a null status would render as "Thất bại" in the UI.
 */
public final class TransactionMapper {

    private static final String DEPOSIT_COUNTERPARTY = "NOVA BANK";

    private TransactionMapper() {
    }

    public record Row(
            long id,
            UUID transferId,
            Direction direction,
            BigDecimal amount,
            BigDecimal balanceAfter,
            String description,
            Instant createdAt,
            String reference,
            String note,
            boolean flagged,
            UUID counterpartyUserId,
            String counterpartyName,
            String counterpartyPhone
    ) {
    }

    public static TransactionItem toItem(Row row, String currency) {
        boolean deposit = row.transferId() == null;
        String reference = deposit ? String.format("DEP-%08d", row.id()) : row.reference();
        Counterparty counterparty = deposit
                ? new Counterparty(null, DEPOSIT_COUNTERPARTY, "")
                : new Counterparty(row.counterpartyUserId(), row.counterpartyName(), row.counterpartyPhone());
        return new TransactionItem(
                Long.toString(row.id()),
                row.transferId(),
                reference,
                deposit ? "DEPOSIT" : "TRANSFER",
                row.direction() == Direction.DEBIT ? "OUTGOING" : "INCOMING",
                counterparty,
                row.amount(),
                currency,
                row.balanceAfter(),
                "COMPLETED",
                deposit ? false : row.flagged(),
                row.note(),
                row.description(),
                row.createdAt(),
                row.createdAt());
    }

    public static String nextCursor(List<TransactionItem> items, int limit) {
        if (items.size() < limit || items.isEmpty()) {
            return null;
        }
        return items.get(items.size() - 1).id();
    }
}
