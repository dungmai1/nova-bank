package com.novabank.wallet.web;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.wallet.security.GatewayGuardFilter;
import com.novabank.wallet.service.WalletService;
import com.novabank.wallet.web.dto.WalletDtos.WalletsResponse;

@RestController
@RequestMapping("/api/v1/wallets")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping
    public WalletsResponse wallets(@RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId) {
        return walletService.walletsFor(userId);
    }

    @GetMapping("/summary")
    public WalletsResponse summary(@RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId) {
        return walletService.walletsFor(userId);
    }
}
