package com.novabank.wallet.service;

import java.time.Instant;
import java.util.UUID;

import com.novabank.wallet.domain.Direction;
import com.novabank.wallet.error.ApiException;

/**
 * Parsed and validated query parameters for the customer transaction history.
 * Pure: no I/O, so the validation rules are unit-testable without a database.
 */
public record TransactionFilter(int limit, Long cursor, Direction direction, Instant from, Instant to,
                                UUID walletId) {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    public static TransactionFilter parse(Integer limit, String cursor, String direction,
                                          Instant from, Instant to, UUID walletId) {
        int resolvedLimit = limit == null ? DEFAULT_LIMIT : limit;
        if (resolvedLimit < 1 || resolvedLimit > MAX_LIMIT) {
            throw ApiException.badRequest("invalid_limit",
                    "limit must be between 1 and " + MAX_LIMIT);
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("invalid_date_range", "from must not be after to");
        }
        return new TransactionFilter(resolvedLimit, parseCursor(cursor), parseDirection(direction),
                from, to, walletId);
    }

    private static Long parseCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(cursor.trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("invalid_cursor", "cursor must be a transaction id");
        }
    }

    private static Direction parseDirection(String direction) {
        if (direction == null || direction.isBlank()) {
            return null;
        }
        return switch (direction.trim().toUpperCase()) {
            case "INCOMING" -> Direction.CREDIT;
            case "OUTGOING" -> Direction.DEBIT;
            default -> throw ApiException.badRequest("invalid_direction",
                    "direction must be INCOMING or OUTGOING");
        };
    }
}
