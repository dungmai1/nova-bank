package com.novabank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.novabank.wallet.domain.Direction;
import com.novabank.wallet.error.ApiException;

class TransactionFilterTest {

    private static String codeOf(Throwable t) {
        return ((ApiException) t).getCode();
    }

    @Test
    void defaultsTo20AndNoFilters() {
        TransactionFilter f = TransactionFilter.parse(null, null, null, null, null, null);
        assertThat(f.limit()).isEqualTo(20);
        assertThat(f.cursor()).isNull();
        assertThat(f.direction()).isNull();
        assertThat(f.from()).isNull();
    }

    @Test
    void mapsOutgoingToDebitAndIncomingToCredit() {
        assertThat(TransactionFilter.parse(null, null, "OUTGOING", null, null, null).direction())
                .isEqualTo(Direction.DEBIT);
        assertThat(TransactionFilter.parse(null, null, "INCOMING", null, null, null).direction())
                .isEqualTo(Direction.CREDIT);
    }

    @Test
    void rejectsUnknownDirection() {
        assertThatThrownBy(() -> TransactionFilter.parse(null, null, "SIDEWAYS", null, null, null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_direction"));
    }

    @Test
    void rejectsLimitOutside1To100() {
        assertThatThrownBy(() -> TransactionFilter.parse(0, null, null, null, null, null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_limit"));
        assertThatThrownBy(() -> TransactionFilter.parse(101, null, null, null, null, null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_limit"));
    }

    @Test
    void rejectsNonNumericCursor() {
        assertThatThrownBy(() -> TransactionFilter.parse(null, "abc", null, null, null, null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_cursor"));
    }

    @Test
    void rejectsInvertedDateRange() {
        assertThatThrownBy(() -> TransactionFilter.parse(null, null, null,
                Instant.parse("2026-11-23T00:00:00Z"), Instant.parse("2026-11-01T00:00:00Z"), null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_date_range"));
    }
}
