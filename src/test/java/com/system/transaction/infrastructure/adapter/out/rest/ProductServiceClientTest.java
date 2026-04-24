package com.System.transaction.infrastructure.adapter.out.rest;

import com.System.transaction.domain.exception.AccountNotFoundException;
import com.System.transaction.domain.model.enums.AccountStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import com.System.transaction.domain.port.out.UpdateBalanceRequest;
import com.System.transaction.domain.port.out.UpdateBalanceResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ProductServiceClientTest {

    private MockRestServiceServer mockServer;
    private ProductServiceClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:8083");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        client = new ProductServiceClient(builder.build());
    }

    @Test
    void debería_validar_cuenta_con_operationType_CREDIT_para_consignacion() {
        UUID accountId = UUID.randomUUID();
        mockServer.expect(requestTo("http://localhost:8083/api/v1/products/" + accountId + "/validation?operationType=CREDIT&amount=200.00"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("operationType", "CREDIT"))
                .andExpect(queryParam("amount", "200.00"))
                .andRespond(withSuccess("""
                        {"accountId":"%s","status":"ACTIVE","currentBalance":500.00,"accountType":"CUENTA_AHORROS"}
                        """.formatted(accountId), MediaType.APPLICATION_JSON));

        AccountValidationResponse response = client.validate(accountId, TransactionType.CONSIGNACION, new BigDecimal("200.00"));

        assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE);
        mockServer.verify();
    }

    @Test
    void debería_validar_cuenta_con_operationType_DEBIT_para_retiro() {
        UUID accountId = UUID.randomUUID();
        mockServer.expect(requestTo("http://localhost:8083/api/v1/products/" + accountId + "/validation?operationType=DEBIT&amount=100.00"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("operationType", "DEBIT"))
                .andExpect(queryParam("amount", "100.00"))
                .andRespond(withSuccess("""
                        {"accountId":"%s","status":"ACTIVE","currentBalance":500.00,"accountType":"CUENTA_AHORROS"}
                        """.formatted(accountId), MediaType.APPLICATION_JSON));

        AccountValidationResponse response = client.validate(accountId, TransactionType.RETIRO, new BigDecimal("100.00"));

        assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE);
        mockServer.verify();
    }

    @Test
    void debería_lanzar_AccountNotFoundException_cuando_cuenta_no_existe() {
        UUID accountId = UUID.randomUUID();
        mockServer.expect(requestTo("http://localhost:8083/api/v1/products/" + accountId + "/validation?operationType=CREDIT&amount=100.00"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withResourceNotFound());

        assertThatThrownBy(() -> client.validate(accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00")))
                .isInstanceOf(AccountNotFoundException.class);
        mockServer.verify();
    }

    @Test
    void debería_enviar_amount_y_operationType_DEBIT_en_body() {
        UUID accountId = UUID.randomUUID();
        UpdateBalanceRequest request = new UpdateBalanceRequest(new BigDecimal("100.00"), "DEBIT");

        mockServer.expect(requestTo("http://localhost:8083/api/v1/products/" + accountId + "/balance"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"amount":100.00,"operationType":"DEBIT"}
                        """))
                .andRespond(withSuccess("""
                        {"accountId":"%s","accountNumber":"1234567890","balance":400.00,"updatedAt":"2026-04-20T22:14:52Z"}
                        """.formatted(accountId), MediaType.APPLICATION_JSON));

        UpdateBalanceResponse response = client.updateBalance(accountId, request);

        assertThat(response.balance()).isEqualByComparingTo("400.00");
        mockServer.verify();
    }

    @Test
    void debería_enviar_amount_y_operationType_CREDIT_en_body() {
        UUID accountId = UUID.randomUUID();
        UpdateBalanceRequest request = new UpdateBalanceRequest(new BigDecimal("200.00"), "CREDIT");

        mockServer.expect(requestTo("http://localhost:8083/api/v1/products/" + accountId + "/balance"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"amount":200.00,"operationType":"CREDIT"}
                        """))
                .andRespond(withSuccess("""
                        {"accountId":"%s","accountNumber":"1234567890","balance":700.00,"updatedAt":"2026-04-20T22:14:52Z"}
                        """.formatted(accountId), MediaType.APPLICATION_JSON));

        UpdateBalanceResponse response = client.updateBalance(accountId, request);

        assertThat(response.balance()).isEqualByComparingTo("700.00");
        mockServer.verify();
    }
}
