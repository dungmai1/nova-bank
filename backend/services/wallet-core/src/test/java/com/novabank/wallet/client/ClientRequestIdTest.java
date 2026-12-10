package com.novabank.wallet.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.security.RequestIdFilter;

/**
 * A transfer's correlation id must reach identity and fraud, otherwise a failed transfer cannot be
 * followed across services.
 */
class ClientRequestIdTest {

    private static final String REQUEST_ID = "abc";

    private final WalletProperties properties = new WalletProperties(
            "internal", "gateway", "http://identity.test", "http://fraud.test", null, null, null, false, false, null);

    @AfterEach
    void clearLoggingContext() {
        MDC.clear();
    }

    @Test
    void identity_lookup_carries_the_correlation_id_of_the_request() {
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new RequestIdInterceptor());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        IdentityClient identity = new IdentityClient(builder, properties);
        MDC.put(RequestIdFilter.MDC_KEY, REQUEST_ID);

        server.expect(requestTo("http://identity.test/internal/v1/users/by-phone/0901000001"))
                .andExpect(header(RequestIdFilter.REQUEST_ID_HEADER, REQUEST_ID))
                .andRespond(withSuccess("""
                        {"userId":"11111111-1111-4111-8111-000000000001","phone":"0901000001",
                         "fullName":"Nam","status":"ACTIVE","tier":"GOLD","kycStatus":"VERIFIED",
                         "createdAt":"2026-01-01T00:00:00Z"}""", MediaType.APPLICATION_JSON));

        IdentityClient.IdentityUser user = identity.byPhone("0901000001");

        assertThat(user.userId()).isNotNull();
        server.verify();
    }

    @Test
    void fraud_evaluation_carries_the_correlation_id_of_the_request() {
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new RequestIdInterceptor());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FraudClient fraud = new FraudClient(builder, properties);
        MDC.put(RequestIdFilter.MDC_KEY, REQUEST_ID);

        server.expect(requestTo("http://fraud.test/internal/v1/evaluations"))
                .andExpect(header(RequestIdFilter.REQUEST_ID_HEADER, REQUEST_ID))
                .andRespond(withSuccess("""
                        {"evaluationId":"22222222-2222-4222-8222-222222222222","decision":"PASS",
                         "score":5,"reasons":[]}""", MediaType.APPLICATION_JSON));

        FraudClient.FraudEvaluation evaluation = fraud.evaluate(new FraudClient.EvaluationRequest(
                UUID.randomUUID(), "0901000001", UUID.randomUUID(), "0901000002", "ACTIVE",
                new BigDecimal("10.00"), "VND", "STANDARD", 0, 1, 30, false));

        assertThat(evaluation.decision()).isEqualTo("PASS");
        server.verify();
    }

    @Test
    void no_header_is_sent_when_there_is_no_request_in_the_logging_context() {
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new RequestIdInterceptor());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        IdentityClient identity = new IdentityClient(builder, properties);

        server.expect(requestTo("http://identity.test/internal/v1/users/by-phone/0901000001"))
                .andExpect(request -> assertThat(request.getHeaders().get(RequestIdFilter.REQUEST_ID_HEADER))
                        .as("an absent correlation id must not be sent as a blank header")
                        .isNull())
                .andRespond(withSuccess("""
                        {"userId":"11111111-1111-4111-8111-000000000001","phone":"0901000001",
                         "fullName":"Nam","status":"ACTIVE","tier":"GOLD","kycStatus":"VERIFIED",
                         "createdAt":"2026-01-01T00:00:00Z"}""", MediaType.APPLICATION_JSON));

        identity.byPhone("0901000001");

        server.verify();
    }
}
