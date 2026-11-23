package com.novabank.wallet.web;

import java.time.Instant;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.wallet.security.GatewayGuardFilter;
import com.novabank.wallet.service.TransactionFilter;
import com.novabank.wallet.service.TransactionQueryService;
import com.novabank.wallet.web.dto.TransactionDtos.TransactionItem;
import com.novabank.wallet.web.dto.TransactionDtos.TransactionListResponse;

/** Customer-facing history, read from the double-entry ledger. */
@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionQueryService transactions;

    public TransactionController(TransactionQueryService transactions) {
        this.transactions = transactions;
    }

    @GetMapping
    public TransactionListResponse list(
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) UUID walletId) {
        return transactions.list(userId,
                TransactionFilter.parse(limit, cursor, direction, from, to, walletId));
    }

    @GetMapping("/{id}")
    public TransactionItem get(@RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
                               @PathVariable long id) {
        return transactions.get(userId, id);
    }
}
