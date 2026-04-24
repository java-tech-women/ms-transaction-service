package com.System.transaction.domain.validation;

import com.System.transaction.domain.exception.AccountNotFoundException;
import com.System.transaction.domain.model.enums.AccountStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.in.CreateTransactionRequest;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import com.System.transaction.domain.port.out.ProductValidationPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountExistsRuleTest {

    @Mock
    private ProductValidationPort productValidationPort;

    private AccountExistsRule rule;

    @BeforeEach
    void setUp() {
        rule = new AccountExistsRule(productValidationPort);
    }

    @Test
    void should_pass_and_populate_context_when_account_exists() {
        UUID accountId = UUID.randomUUID();
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));
        ValidationContext context = new ValidationContext();

        AccountValidationResponse response = new AccountValidationResponse(
                accountId, AccountStatus.ACTIVE, new BigDecimal("500.00"), "CUENTA_AHORROS");
        when(productValidationPort.validate(accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00")))
                .thenReturn(response);

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
        assertThat(context.getAccountValidationResponse()).isNotNull();
        assertThat(context.getAccountValidationResponse().currentBalance()).isEqualByComparingTo("500.00");
        assertThat(context.getAccountValidationResponse().status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void should_throw_AccountNotFoundException_when_product_service_returns_404() {
        UUID accountId = UUID.randomUUID();
        CreateTransactionRequest request = new CreateTransactionRequest(
                accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00"));
        ValidationContext context = new ValidationContext();

        when(productValidationPort.validate(accountId, TransactionType.CONSIGNACION, new BigDecimal("100.00")))
                .thenThrow(new AccountNotFoundException(accountId));

        assertThatThrownBy(() -> rule.validate(request, context))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessageContaining(accountId.toString());
    }
}
