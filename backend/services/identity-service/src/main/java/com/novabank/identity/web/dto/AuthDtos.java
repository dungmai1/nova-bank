package com.novabank.identity.web.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank
            @Pattern(regexp = "^(0[0-9]{9}|\\+84[0-9]{9})$", message = "phone must be a valid Vietnamese mobile number")
            String phone,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 255) String fullName,
            @NotBlank
            @Size(min = 10, max = 72)
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                    message = "password must contain at least one letter and one digit")
            String password
    ) {
    }

    public record LoginRequest(
            @NotBlank String identifier,
            @NotBlank String password
    ) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record LogoutRequest(@NotBlank String refreshToken) {
    }

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresIn,
            UserView user
    ) {
    }

    public record UserView(
            UUID id,
            String phone,
            String email,
            String fullName,
            String status,
            String tier,
            String kycStatus,
            Instant createdAt
    ) {
    }

    public record InternalUserView(
            UUID userId,
            String phone,
            String fullName,
            String status,
            String tier,
            String kycStatus,
            Instant createdAt
    ) {
    }
}
