package com.novabank.wallet.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.novabank.wallet.domain.LedgerEntry;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByTransferId(java.util.UUID transferId);

    java.util.Optional<LedgerEntry> findByTransferIdAndWalletId(java.util.UUID transferId, java.util.UUID walletId);
}
