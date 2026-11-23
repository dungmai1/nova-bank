package com.novabank.wallet.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.domain.Direction;
import com.novabank.wallet.domain.LedgerEntry;
import com.novabank.wallet.domain.Wallet;
import com.novabank.wallet.domain.WalletType;
import com.novabank.wallet.error.ApiException;
import com.novabank.wallet.repository.LedgerEntryRepository;
import com.novabank.wallet.repository.WalletRepository;
import com.novabank.wallet.web.dto.WalletDtos.WalletsResponse;
import com.novabank.wallet.web.dto.WalletDtos.WalletView;

@Service
public class WalletService {

    private final WalletRepository wallets;
    private final LedgerEntryRepository ledgerEntries;
    private final JdbcTemplate jdbc;
    private final WalletProperties properties;

    public WalletService(WalletRepository wallets, LedgerEntryRepository ledgerEntries, JdbcTemplate jdbc,
                         WalletProperties properties) {
        this.wallets = wallets;
        this.ledgerEntries = ledgerEntries;
        this.jdbc = jdbc;
        this.properties = properties;
    }

    /** Upsert avoids a race when two transfers to the same new recipient arrive at once. */
    public Wallet ensurePaymentWallet(UUID userId) {
        jdbc.update("""
                insert into wallets (id, user_id, currency, type, name, balance, status, version, created_at, updated_at)
                values (?, ?, ?, 'PAYMENT', 'Tài khoản thanh toán', 0, 'ACTIVE', 0, now(), now())
                on conflict (user_id, currency, type) do nothing
                """, UUID.randomUUID(), userId, properties.currency());
        return wallets.findByUserIdAndCurrencyAndType(userId, properties.currency(), WalletType.PAYMENT)
                .orElseThrow(() -> ApiException.internal("wallet_provisioning_failed",
                        "Could not provision wallet"));
    }

    public WalletsResponse walletsFor(UUID userId) {
        ensurePaymentWallet(userId);
        List<WalletView> items = wallets.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(WalletService::toView)
                .toList();
        BigDecimal total = items.stream()
                .map(WalletView::balance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new WalletsResponse(items, total, items.size(), properties.currency());
    }

    @Transactional
    public Wallet internalCredit(UUID userId, BigDecimal amount, String note) {
        Wallet wallet = ensurePaymentWallet(userId);
        List<Wallet> locked = wallets.lockAllByIdIn(List.of(wallet.getId()));
        Wallet lockedWallet = locked.get(0);
        lockedWallet.credit(amount);
        wallets.save(lockedWallet);
        ledgerEntries.save(new LedgerEntry(
                null,
                lockedWallet.getId(),
                Direction.CREDIT,
                amount,
                lockedWallet.getBalance(),
                note == null || note.isBlank() ? "Nạp tiền vào tài khoản" : note,
                Instant.now()));
        return lockedWallet;
    }

    public static WalletView toView(Wallet wallet) {
        return new WalletView(
                wallet.getId(),
                wallet.getName(),
                wallet.getType().name(),
                wallet.getCurrency(),
                wallet.getBalance(),
                wallet.getStatus(),
                wallet.getCreatedAt());
    }
}
