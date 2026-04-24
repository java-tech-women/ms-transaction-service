package com.System.transaction.domain.model.strategy;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.AccountStatus;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import com.System.transaction.domain.port.out.ProductBalancePort;
import com.System.transaction.domain.port.out.UpdateBalanceResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsignacionStrategyTest {

    @Mock
    private ProductBalancePort productBalancePort;

    private ConsignacionStrategy strategy;

    @BeforeEach
    void setUp() {
        strategy = new ConsignacionStrategy(productBalancePort);
    }

    @Test
    void should_support_only_consignacion() {
        assertThat(strategy.supports(TransactionType.CONSIGNACION)).isTrue();
        assertThat(strategy.supports(TransactionType.RETIRO)).isFalse();
    }

    @Test
    void should_call_product_service_with_CREDIT_and_return_response() {
        UUID accountId = UUID.randomUUID();
        BigDecimal amount = new BigDecimal("200.00");
        Transaction transaction = buildTransaction(accountId, amount, TransactionType.CONSIGNACION);
        AccountValidationResponse validation = new AccountValidationResponse(
                accountId, AccountStatus.ACTIVE, new BigDecimal("500.00"), "CUENTA_AHORROS");

        UpdateBalanceResponse expected = new UpdateBalanceResponse(
                accountId, "5306076407", new BigDecimal("700.00"), "2026-04-20T22:14:52Z");
        when(productBalancePort.updateBalance(eq(accountId), any())).thenReturn(expected);

        UpdateBalanceResponse result = strategy.execute(transaction, validation);

        assertThat(result.balance()).isEqualByComparingTo("700.00");
        verify(productBalancePort).updateBalance(eq(accountId),
                argThat(req -> "CREDIT".equals(req.operationType())
                        && req.amount().compareTo(amount) == 0));
    }

    private Transaction buildTransaction(UUID accountId, BigDecimal amount, TransactionType type) {
        return Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(accountId)
                .transactionType(type)
                .amount(amount)
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();
    }
}
