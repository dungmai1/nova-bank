package com.novabank.wallet.bootstrap;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.domain.Direction;
import com.novabank.wallet.domain.LedgerEntry;
import com.novabank.wallet.domain.Transfer;
import com.novabank.wallet.domain.TransferStatus;
import com.novabank.wallet.domain.Wallet;
import com.novabank.wallet.domain.WalletType;
import com.novabank.wallet.repository.LedgerEntryRepository;
import com.novabank.wallet.repository.TransferRepository;
import com.novabank.wallet.repository.WalletRepository;

/**
 * Stable demo data (same user ids as Identity's seeder) so the existing dashboard has realistic
 * balances, transactions and a 12-month spending chart before the frontend is wired.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    public static final UUID NAM = UUID.fromString("11111111-1111-4111-8111-000000000001");
    public static final UUID HUNG = UUID.fromString("11111111-1111-4111-8111-000000000002");
    public static final UUID ANH = UUID.fromString("11111111-1111-4111-8111-000000000003");

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final WalletRepository wallets;
    private final TransferRepository transfers;
    private final LedgerEntryRepository ledgerEntries;
    private final WalletProperties properties;

    public DemoDataSeeder(WalletRepository wallets, TransferRepository transfers,
                          LedgerEntryRepository ledgerEntries, WalletProperties properties) {
        this.wallets = wallets;
        this.transfers = transfers;
        this.ledgerEntries = ledgerEntries;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.demoSeed()) {
            return;
        }
        if (wallets.findByUserIdAndCurrencyAndType(NAM, properties.currency(), WalletType.SAVINGS).isPresent()) {
            return;
        }

        Instant now = Instant.now();
        Instant openedAt = now.minus(400, ChronoUnit.DAYS);

        Wallet namPayment = wallet(NAM, WalletType.PAYMENT, "Tài khoản thanh toán",
                new BigDecimal("40000000"), openedAt);
        Wallet namSavings = wallet(NAM, WalletType.SAVINGS, "Tài khoản tiết kiệm",
                new BigDecimal("42000000"), openedAt);
        Wallet hungPayment = wallet(HUNG, WalletType.PAYMENT, "Tài khoản thanh toán",
                new BigDecimal("26450000"), openedAt);
        Wallet anhPayment = wallet(ANH, WalletType.PAYMENT, "Tài khoản thanh toán",
                new BigDecimal("20000000"), openedAt);
        wallets.saveAll(List.of(namPayment, namSavings, hungPayment, anhPayment));

        for (Wallet wallet : List.of(namPayment, namSavings, hungPayment, anhPayment)) {
            ledgerEntries.save(new LedgerEntry(null, wallet.getId(), Direction.CREDIT, wallet.getBalance(),
                    wallet.getBalance(), "Số dư ban đầu", openedAt));
        }

        seedTransfers(now, namPayment, hungPayment, anhPayment);
        log.info("Seeded demo wallets and transfer history (total {} {})",
                namPayment.getBalance().add(namSavings.getBalance())
                        .add(hungPayment.getBalance()).add(anhPayment.getBalance()),
                properties.currency());
    }

    private Wallet wallet(UUID userId, WalletType type, String name, BigDecimal balance, Instant createdAt) {
        return new Wallet(UUID.randomUUID(), userId, properties.currency(), type, name, balance, createdAt);
    }

    private void seedTransfers(Instant now, Wallet nam, Wallet hung, Wallet anh) {
        Party namParty = new Party(nam, NAM, "Nguyễn Văn Nam", "0901000001");
        Party hungParty = new Party(hung, HUNG, "Trần Hùng", "0901000002");
        Party anhParty = new Party(anh, ANH, "Lê Minh Anh", "0901000003");
        List<Party> parties = List.of(namParty, hungParty, anhParty);

        String[] notes = {"Chuyển khoản", "Thanh toán hóa đơn", "Tiền ăn", "Mua sắm",
                "Trả nợ", "Lương", "Hoàn tiền"};
        Random random = new Random(42);
        List<SeedTransfer> planned = new ArrayList<>();
        for (int i = 0; i < 34; i++) {
            Party sender = (i % 5 == 0) ? parties.get(1 + random.nextInt(2)) : namParty;
            Party recipient = sender == namParty
                    ? parties.get(1 + random.nextInt(2))
                    : namParty;
            int daysAgo = i < 6 ? i : random.nextInt(360);
            Instant when = now.minus(daysAgo, ChronoUnit.DAYS)
                    .minus(random.nextInt(10) + 8, ChronoUnit.HOURS);
            BigDecimal amount = BigDecimal.valueOf((random.nextInt(70) + 5) * 100_000L);
            planned.add(new SeedTransfer(sender, recipient, amount, notes[random.nextInt(notes.length)], when));
        }
        planned.sort(Comparator.comparing(SeedTransfer::when));

        int index = 1;
        for (SeedTransfer seed : planned) {
            if (seed.sender().wallet().getBalance().compareTo(seed.amount()) < 0) {
                continue;
            }
            seed.sender().wallet().debit(seed.amount());
            seed.recipient().wallet().credit(seed.amount());

            UUID transferId = UUID.randomUUID();
            transfers.save(new Transfer(
                    transferId,
                    "TRFDEMO" + String.format("%06d", index),
                    "seed-" + String.format("%04d", index),
                    "0".repeat(64),
                    seed.sender().userId(),
                    seed.sender().name(),
                    seed.sender().phone(),
                    seed.sender().wallet().getId(),
                    seed.recipient().userId(),
                    seed.recipient().name(),
                    seed.recipient().phone(),
                    seed.recipient().wallet().getId(),
                    seed.amount(),
                    properties.currency(),
                    seed.note(),
                    TransferStatus.COMPLETED,
                    false,
                    "PASS",
                    null,
                    seed.when(),
                    seed.when()));
            ledgerEntries.saveAll(List.of(
                    new LedgerEntry(transferId, seed.sender().wallet().getId(), Direction.DEBIT,
                            seed.amount(), seed.sender().wallet().getBalance(),
                            "Chuyển tiền đến " + seed.recipient().name(), seed.when()),
                    new LedgerEntry(transferId, seed.recipient().wallet().getId(), Direction.CREDIT,
                            seed.amount(), seed.recipient().wallet().getBalance(),
                            "Nhận tiền từ " + seed.sender().name(), seed.when())));
            index++;
        }
        wallets.saveAll(List.of(nam, hung, anh));
    }

    private record Party(Wallet wallet, UUID userId, String name, String phone) {
    }

    private record SeedTransfer(Party sender, Party recipient, BigDecimal amount, String note, Instant when) {
    }
}
