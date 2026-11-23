package com.novabank.wallet.error;

import java.util.List;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final boolean retryable;
    private final List<String> reasons;

    public ApiException(HttpStatus status, String code, String message, boolean retryable, List<String> reasons) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryable = retryable;
        this.reasons = reasons == null ? List.of() : List.copyOf(reasons);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public List<String> getReasons() {
        return reasons;
    }

    public static ApiException badRequest(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message, false, null);
    }

    public static ApiException forbidden(String code, String message, List<String> reasons) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message, false, reasons);
    }

    public static ApiException notFound(String code, String message) {
        return new ApiException(HttpStatus.NOT_FOUND, code, message, false, null);
    }

    public static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message, false, null);
    }

    public static ApiException unprocessable(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message, false, null);
    }

    public static ApiException unavailable(String code, String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, code, message, true, null);
    }

    public static ApiException internal(String code, String message) {
        return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, code, message, true, null);
    }
}
