package com.novabank.notification.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** One correlation id per request: in the logging context while it runs, echoed, never leaked. */
class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearLoggingContext() {
        MDC.clear();
    }

    @Test
    void uses_the_caller_request_id_in_the_logging_context_and_echoes_it() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/wallets");
        request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "abc");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] duringRequest = new String[1];
        MockFilterChain chain = loggingContextInto(duringRequest);

        filter.doFilter(request, response, chain);

        assertThat(duringRequest[0]).isEqualTo("abc");
        assertThat(response.getHeader(RequestIdFilter.REQUEST_ID_HEADER)).isEqualTo("abc");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY))
                .as("the logging context must not carry over to the next request")
                .isNull();
    }

    @Test
    void generates_an_id_when_the_caller_sends_none() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/wallets");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] duringRequest = new String[1];
        MockFilterChain chain = loggingContextInto(duringRequest);

        filter.doFilter(request, response, chain);

        assertThat(duringRequest[0]).isNotBlank();
        assertThat(response.getHeader(RequestIdFilter.REQUEST_ID_HEADER)).isEqualTo(duringRequest[0]);
    }

    private static MockFilterChain loggingContextInto(String[] duringRequest) {
        return new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest request, HttpServletResponse response) {
                duringRequest[0] = MDC.get(RequestIdFilter.MDC_KEY);
            }
        });
    }
}
