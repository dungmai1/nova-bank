package com.novabank.identity.security;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.novabank.identity.config.IdentityProperties;
import com.novabank.identity.service.AuthService;
import com.novabank.identity.web.InternalUserController;
import com.novabank.identity.web.UserController;
import com.novabank.identity.web.dto.AuthDtos.InternalUserView;

/** The real identity SecurityConfig + InternalTokenFilter in front of the real controllers. */
@WebMvcTest({InternalUserController.class, UserController.class})
@Import({SecurityConfig.class, InternalTokenFilter.class})
class SecurityChainTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AuthService authService;
    @MockitoBean
    JwtService jwtService;
    @MockitoBean
    JwtDecoder jwtDecoder;
    @TestConfiguration
    static class Props {
        @Bean
        IdentityProperties identityProperties() {
            return new IdentityProperties(null, null, null, "internal-secret", false, "novabank-identity");
        }
    }

    @Test
    void internal_endpoints_require_the_internal_token() throws Exception {
        UUID id = UUID.randomUUID();
        when(authService.internalById(id)).thenReturn(new InternalUserView(
                id, "0901000001", "Nam", "ACTIVE", "GOLD", "VERIFIED", Instant.now()));

        mvc.perform(get("/internal/v1/users/{id}", id))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("internal_token_required"));
        mvc.perform(get("/internal/v1/users/{id}", id).header("X-Internal-Token", "guess"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/v1/users/{id}", id).header("X-Internal-Token", "internal-secret"))
                .andExpect(status().isOk());
    }

    @Test
    void user_endpoints_need_a_bearer_token_and_auth_endpoints_are_public() throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));
        mvc.perform(get("/api/v1/something-else"))
                .andExpect(status().isUnauthorized());
    }
}
