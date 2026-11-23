package com.novabank.wallet.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void unsupportedMethodIs405Not500() {
        ResponseEntity<ProblemDetail> response =
                handler.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("POST"));
        assertThat(response.getStatusCode().value()).isEqualTo(405);
        assertThat(response.getBody().getProperties()).containsEntry("code", "method_not_allowed");
        assertThat(response.getBody().getProperties()).doesNotContainKey("retryable");
    }
}
