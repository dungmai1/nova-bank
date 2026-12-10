package com.novabank.wallet.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.novabank.wallet.config.WalletProperties;

/** Wallet Core must only act on requests that carry the gateway's shared token. */
class GatewayGuardFilterTest {

    private static final String TOKEN = "gateway-secret";
    private final GatewayGuardFilter filter = new GatewayGuardFilter(new WalletProperties(
            null, TOKEN, null, null, null, null, null, false, false, null));

    @Test
    void rejects_a_request_without_the_gateway_token() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/wallets");
        request.addHeader("X-User-Id", UUID.randomUUID().toString());
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("gateway_token_required");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void rejects_a_wrong_gateway_token() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/wallets");
        request.addHeader("X-Gateway-Token", "guess");
        request.addHeader("X-User-Id", UUID.randomUUID().toString());
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void rejects_a_valid_token_with_a_malformed_user_id() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/wallets");
        request.addHeader("X-Gateway-Token", TOKEN);
        request.addHeader("X-User-Id", "not-a-uuid");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("invalid_user_id");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void passes_identity_through_as_request_attributes_when_the_token_matches() throws Exception {
        UUID userId = UUID.randomUUID();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/wallets");
        request.addHeader("X-Gateway-Token", TOKEN);
        request.addHeader("X-User-Id", userId.toString());
        request.addHeader("X-User-Name", "Nguy%E1%BB%85n+V%C4%83n+Nam");
        request.addHeader("X-User-Tier", "GOLD");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(request.getAttribute(GatewayGuardFilter.ATTR_USER_ID)).isEqualTo(userId);
        assertThat(request.getAttribute(GatewayGuardFilter.ATTR_USER_NAME)).isEqualTo("Nguyễn Văn Nam");
        assertThat(request.getAttribute(GatewayGuardFilter.ATTR_USER_TIER)).isEqualTo("GOLD");
    }

    @Test
    void does_not_guard_actuator_paths() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
    }
}
