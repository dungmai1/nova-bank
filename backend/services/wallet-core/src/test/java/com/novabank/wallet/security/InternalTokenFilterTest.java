package com.novabank.wallet.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.novabank.wallet.config.WalletProperties;

/** /internal/** includes the demo-credit endpoint, so the token check must hold. */
class InternalTokenFilterTest {

    private final InternalTokenFilter filter = new InternalTokenFilter(new WalletProperties(
            "internal-secret", null, null, null, null, null, null, false, false, null));

    @Test
    void rejects_internal_calls_without_or_with_a_wrong_token() throws Exception {
        for (String header : new String[] {null, "guess"}) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/internal/v1/wallets/x/credit");
            if (header != null) {
                request.addHeader("X-Internal-Token", header);
            }
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(request, response, chain);

            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(chain.getRequest()).isNull();
        }
    }

    @Test
    void lets_a_matching_token_through() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/v1/wallets/x");
        request.addHeader("X-Internal-Token", "internal-secret");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }
}
