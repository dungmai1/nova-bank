package com.novabank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.novabank.wallet.domain.Direction;

class TransactionMapperTest {

    private static final UUID TRANSFER_ID = UUID.fromString("22222222-2222-4222-8222-000000000001");
    private static final UUID COUNTERPARTY = UUID.fromString("22222222-2222-4222-8222-000000000002");
    private static final Instant WHEN = Instant.parse("2026-11-23T08:30:12Z");

    private static TransactionMapper.Row transfer(Direction direction) {
        return new TransactionMapper.Row(1245L, TRANSFER_ID, direction, new BigDecimal("500000.00"),
                new BigDecimal("39500000.00"), "Chuyển tiền đến Trần Hùng", WHEN,
                "TRF2026112315301200042", "Tiền ăn", true, COUNTERPARTY, "Trần Hùng", "0901000002");
    }

    @Test
    void debitBecomesOutgoingTransfer() {
        var item = TransactionMapper.toItem(transfer(Direction.DEBIT), "VND");
        assertThat(item.id()).isEqualTo("1245");
        assertThat(item.type()).isEqualTo("TRANSFER");
        assertThat(item.direction()).isEqualTo("OUTGOING");
        assertThat(item.status()).isEqualTo("COMPLETED");
        assertThat(item.reference()).isEqualTo("TRF2026112315301200042");
        assertThat(item.counterparty().name()).isEqualTo("Trần Hùng");
        assertThat(item.completedAt()).isEqualTo(item.createdAt());
        assertThat(item.currency()).isEqualTo("VND");
    }

    @Test
    void flaggedTransferKeepsTheFraudFlag() {
        var item = TransactionMapper.toItem(transfer(Direction.DEBIT), "VND");
        assertThat(item.flagged()).isTrue();
    }

    @Test
    void creditBecomesIncoming() {
        assertThat(TransactionMapper.toItem(transfer(Direction.CREDIT), "VND").direction())
                .isEqualTo("INCOMING");
    }

    @Test
    void depositIsCompletedNovaBankWithoutPhone() {
        var row = new TransactionMapper.Row(9L, null, Direction.CREDIT, new BigDecimal("5000000.00"),
                new BigDecimal("44500000.00"), "Nạp tiền vào tài khoản", WHEN, null, null, false, null, null, null);
        var item = TransactionMapper.toItem(row, "VND");
        assertThat(item.type()).isEqualTo("DEPOSIT");
        assertThat(item.status()).isEqualTo("COMPLETED");
        assertThat(item.flagged()).isFalse();
        assertThat(item.reference()).isEqualTo("DEP-00000009");
        assertThat(item.counterparty().name()).isEqualTo("NOVA BANK");
        assertThat(item.counterparty().phone()).isEmpty();
        assertThat(item.counterparty().userId()).isNull();
        assertThat(item.note()).isNull();
        assertThat(item.description()).isEqualTo("Nạp tiền vào tài khoản");
    }

    @Test
    void nextCursorIsNullForPartialPage() {
        assertThat(TransactionMapper.nextCursor(
                List.of(TransactionMapper.toItem(transfer(Direction.DEBIT), "VND")), 20)).isNull();
    }

    @Test
    void nextCursorIsLastIdForFullPage() {
        assertThat(TransactionMapper.nextCursor(
                List.of(TransactionMapper.toItem(transfer(Direction.DEBIT), "VND")), 1)).isEqualTo("1245");
    }
}
