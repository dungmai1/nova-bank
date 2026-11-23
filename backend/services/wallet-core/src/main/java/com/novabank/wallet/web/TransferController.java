package com.novabank.wallet.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.wallet.security.GatewayGuardFilter;
import com.novabank.wallet.service.TransferService;
import com.novabank.wallet.web.dto.TransferDtos.TransferListResponse;
import com.novabank.wallet.web.dto.TransferDtos.TransferRequest;
import com.novabank.wallet.web.dto.TransferDtos.TransferResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/transfers")
@Validated
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    public ResponseEntity<TransferResponse> create(
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_NAME) String userName,
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_PHONE) String userPhone,
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_TIER) String userTier,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {

        TransferService.TransferOutcome outcome =
                transferService.initiate(userId, userName, userPhone, userTier, idempotencyKey, request);

        HttpStatus status = outcome.replay() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .header("Idempotent-Replay", Boolean.toString(outcome.replay()))
                .body(outcome.response());
    }

    @GetMapping
    public TransferListResponse list(
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
            @RequestParam(defaultValue = "20") int limit) {
        var items = transferService.recent(userId, limit);
        return new TransferListResponse(items, items.size());
    }

    @GetMapping("/{transferId}")
    public TransferResponse get(
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
            @PathVariable UUID transferId) {
        return transferService.get(userId, transferId).response();
    }
}
