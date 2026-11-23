package com.novabank.wallet.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.wallet.domain.Wallet;
import com.novabank.wallet.service.WalletService;
import com.novabank.wallet.web.dto.WalletDtos.CreditRequest;
import com.novabank.wallet.web.dto.WalletDtos.InternalWalletView;
import com.novabank.wallet.web.dto.WalletDtos.WalletView;

import jakarta.validation.Valid;

/**
 * Operational/internal API: wallet provisioning and demo funding. Guarded by X-Internal-Token
 * and never routed by the public API Gateway.
 */
@RestController
@RequestMapping("/internal/v1/wallets")
public class InternalWalletController {

    private final WalletService walletService;

    public InternalWalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @PostMapping("/{userId}/ensure")
    public WalletView ensure(@PathVariable UUID userId) {
        return WalletService.toView(walletService.ensurePaymentWallet(userId));
    }

    @PostMapping("/{userId}/credit")
    @ResponseStatus(HttpStatus.CREATED)
    public InternalWalletView credit(@PathVariable UUID userId, @Valid @RequestBody CreditRequest request) {
        Wallet wallet = walletService.internalCredit(userId, request.amount(), request.note());
        return new InternalWalletView(wallet.getId(), wallet.getUserId(), wallet.getType().name(),
                wallet.getCurrency(), wallet.getBalance(), wallet.getStatus());
    }

    @GetMapping("/{userId}")
    public java.util.List<InternalWalletView> wallets(@PathVariable UUID userId) {
        return walletService.walletsFor(userId).items().stream()
                .map(w -> new InternalWalletView(w.id(), userId, w.type(), w.currency(), w.balance(), w.status()))
                .toList();
    }
}
