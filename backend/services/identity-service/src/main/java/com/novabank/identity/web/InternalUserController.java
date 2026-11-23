package com.novabank.identity.web;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.identity.service.AuthService;
import com.novabank.identity.web.dto.AuthDtos.InternalUserView;

/** Service-to-service API used by Wallet Core. Not reachable through the public gateway. */
@RestController
@RequestMapping("/internal/v1/users")
public class InternalUserController {

    private final AuthService authService;

    public InternalUserController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/by-phone/{phone}")
    public InternalUserView byPhone(@PathVariable String phone) {
        return authService.internalByPhone(phone);
    }

    @GetMapping("/{userId}")
    public InternalUserView byId(@PathVariable UUID userId) {
        return authService.internalById(userId);
    }
}
