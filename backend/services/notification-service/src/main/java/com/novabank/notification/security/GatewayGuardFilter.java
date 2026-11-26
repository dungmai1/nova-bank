package com.novabank.notification.security;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.novabank.notification.config.NotificationProperties;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Same edge contract as Wallet Core: only gateway-signed requests with identity headers. */
@Component
public class GatewayGuardFilter extends OncePerRequestFilter {

    public static final String GATEWAY_TOKEN_HEADER = "X-Gateway-Token";
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_PHONE_HEADER = "X-User-Phone";
    public static final String USER_NAME_HEADER = "X-User-Name";

    public static final String ATTR_USER_ID = "userId";
    public static final String ATTR_USER_PHONE = "userPhone";
    public static final String ATTR_USER_NAME = "userName";

    private final byte[] expectedToken;

    public GatewayGuardFilter(NotificationProperties properties) {
        this.expectedToken = properties.gatewayToken().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = request.getHeader(GATEWAY_TOKEN_HEADER);
        String userId = request.getHeader(USER_ID_HEADER);
        if (token == null
                || !MessageDigest.isEqual(expectedToken, token.getBytes(StandardCharsets.UTF_8))
                || userId == null) {
            unauthorized(response, "gateway_token_required", "Request must come through the API Gateway");
            return;
        }
        try {
            request.setAttribute(ATTR_USER_ID, UUID.fromString(userId));
        } catch (IllegalArgumentException e) {
            unauthorized(response, "invalid_user_id", "Gateway supplied an invalid user id");
            return;
        }
        request.setAttribute(ATTR_USER_PHONE, decode(request.getHeader(USER_PHONE_HEADER), ""));
        request.setAttribute(ATTR_USER_NAME, decode(request.getHeader(USER_NAME_HEADER), "Nova Bank User"));
        chain.doFilter(request, response);
    }

    private static String decode(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static void unauthorized(HttpServletResponse response, String code, String detail) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/problem+json");
        response.getWriter().write("""
                {"type":"about:blank","title":"Unauthorized","status":401,"code":"%s","detail":"%s"}"""
                .formatted(code, detail));
    }
}
