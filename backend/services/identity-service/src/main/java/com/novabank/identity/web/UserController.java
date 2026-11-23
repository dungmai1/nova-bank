package com.novabank.identity.web;

import java.util.UUID;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.novabank.identity.service.AuthService;
import com.novabank.identity.web.dto.AuthDtos.UserView;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final AuthService authService;

    public UserController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/me")
    public UserView me(JwtAuthenticationToken authentication) {
        return authService.me(UUID.fromString(authentication.getName()));
    }
}
