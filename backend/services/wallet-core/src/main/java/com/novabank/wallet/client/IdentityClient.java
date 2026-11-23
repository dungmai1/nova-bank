package com.novabank.wallet.client;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.error.ApiException;

@Component
public class IdentityClient {

    private static final Logger log = LoggerFactory.getLogger(IdentityClient.class);

    private final RestClient restClient;

    public IdentityClient(RestClient.Builder builder, WalletProperties properties) {
        this.restClient = builder
                .baseUrl(properties.identityBaseUrl())
                .defaultHeader("X-Internal-Token", properties.internalToken())
                .build();
    }

    public IdentityUser byPhone(String phone) {
        try {
            return restClient.get()
                    .uri("/internal/v1/users/by-phone/{phone}", phone)
                    .retrieve()
                    .body(IdentityUser.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw ApiException.unprocessable("recipient_not_found", "No Nova Bank user with this phone number");
        } catch (RestClientException e) {
            log.warn("Identity lookup by phone failed: {}", e.getMessage());
            throw ApiException.unavailable("identity_unavailable", "Identity service is unavailable");
        }
    }

    public IdentityUser byId(UUID userId) {
        try {
            return restClient.get()
                    .uri("/internal/v1/users/{userId}", userId)
                    .retrieve()
                    .body(IdentityUser.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw ApiException.unprocessable("recipient_not_found", "User no longer exists");
        } catch (RestClientException e) {
            log.warn("Identity lookup by id failed: {}", e.getMessage());
            throw ApiException.unavailable("identity_unavailable", "Identity service is unavailable");
        }
    }

    public record IdentityUser(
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
