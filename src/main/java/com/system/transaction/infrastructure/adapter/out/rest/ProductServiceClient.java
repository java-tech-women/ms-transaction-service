package com.System.transaction.infrastructure.adapter.out.rest;

import com.System.transaction.domain.exception.AccountNotFoundException;
import com.System.transaction.domain.exception.ProductServiceUnavailableException;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import com.System.transaction.domain.port.out.ProductBalancePort;
import com.System.transaction.domain.port.out.ProductValidationPort;
import com.System.transaction.domain.port.out.UpdateBalanceRequest;
import com.System.transaction.domain.port.out.UpdateBalanceResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProductServiceClient implements ProductValidationPort, ProductBalancePort {

    private final RestClient productRestClient;

    @Override
    @CircuitBreaker(name = "productValidation", fallbackMethod = "validationFallback")
    public AccountValidationResponse validate(UUID accountId, TransactionType transactionType, java.math.BigDecimal amount) {
        String operationType = transactionType.getOperationType();
        log.info("Sending validation to product-service: accountId={}, operationType={}, amount={}",
                accountId, operationType, amount);
        return productRestClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/products/{accountId}/validation")
                        .queryParam("operationType", operationType)
                        .queryParam("amount", amount)
                        .build(accountId))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (request, response) -> {
                    if (response.getStatusCode() == HttpStatus.NOT_FOUND) {
                        throw new AccountNotFoundException(accountId);
                    }
                    throw new RuntimeException("Client error: " + response.getStatusCode());
                })
                .body(AccountValidationResponse.class);
    }

    @Override
    @CircuitBreaker(name = "productBalance", fallbackMethod = "balanceFallback")
    public UpdateBalanceResponse updateBalance(UUID accountId, UpdateBalanceRequest request) {
        log.info("Sending balance update to product-service: accountId={}, request={}",
                accountId, request);
        return productRestClient.post()
                .uri("/api/v1/products/{accountId}/balance", accountId)
                .body(request)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, response) -> {
                    throw new RuntimeException("Balance update error: " + response.getStatusCode());
                })
                .body(UpdateBalanceResponse.class);
    }

    private AccountValidationResponse validationFallback(UUID accountId, TransactionType transactionType, java.math.BigDecimal amount, Exception e) {
        log.error("Circuit breaker OPEN for productValidation. accountId={}. Error: {}",
                accountId, e.getMessage());
        throw new ProductServiceUnavailableException();
    }

    private UpdateBalanceResponse balanceFallback(UUID accountId, UpdateBalanceRequest request, Exception e) {
        log.error("Circuit breaker OPEN for productBalance. accountId={}. Error: {}",
                accountId, e.getMessage());
        throw new ProductServiceUnavailableException();
    }
}
