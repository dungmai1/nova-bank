package com.novabank.identity.error;

import org.springframework.http.HttpStatus;

/**
 * Reuse: the family revoke this same call committed must survive the 401 that reports it, so this
 * failure alone is listed in {@code noRollbackFor}. Every other refusal rolls back as usual.
 */
public class ReuseDetectedException extends ApiException {

    public ReuseDetectedException() {
        super(HttpStatus.UNAUTHORIZED, "invalid_refresh_token", "Refresh token is invalid or expired");
    }
}
