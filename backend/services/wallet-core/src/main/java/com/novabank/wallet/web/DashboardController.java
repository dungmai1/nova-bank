package com.novabank.wallet.web;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.wallet.security.GatewayGuardFilter;
import com.novabank.wallet.service.SpendingService;
import com.novabank.wallet.web.dto.DashboardDtos.SpendingResponse;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final SpendingService spendingService;

    public DashboardController(SpendingService spendingService) {
        this.spendingService = spendingService;
    }

    @GetMapping("/spending")
    public SpendingResponse spending(
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
            @RequestParam(defaultValue = "7d") String range) {
        return spendingService.spending(userId, range);
    }
}
