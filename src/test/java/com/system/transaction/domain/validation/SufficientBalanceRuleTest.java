package com.System.transaction.domain.validation;

import com.System.transaction.domain.exception.InsufficientBalanceException;
import com.System.transaction.domain.model.enums.AccountStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.in.CreateTransactionRequest;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SufficientBalanceRuleTest {

    private SufficientBalanceRule rule;

    @BeforeEach
    void setUp() {
        rule = new SufficientBalanceRule();
    }

    @Test
    void should_pass_retiro_when_balance_is_sufficient() {
        ValidationContext context = buildContext(AccountStatus.ACTIVE, new BigDecimal("500.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.RETIRO, new BigDecimal("300.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }

    @Test
    void should_pass_retiro_when_balance_equals_amount() {
        ValidationContext context = buildContext(AccountStatus.ACTIVE, new BigDecimal("100.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.RETIRO, new BigDecimal("100.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }

    @Test
    void should_throw_InsufficientBalanceException_when_balance_is_insufficient() {
        ValidationContext context = buildContext(AccountStatus.ACTIVE, new BigDecimal("200.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.RETIRO, new BigDecimal("500.00"));

        assertThatThrownBy(() -> rule.validate(request, context))
                .isInstanceOf(InsufficientBalanceException.class)
                .hasMessageContaining("200.00")
                .hasMessageContaining("500.00");
    }

    @Test
    void should_skip_balance_check_for_consignacion() {
        ValidationContext context = buildContext(AccountStatus.ACTIVE, BigDecimal.ZERO);
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("999.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }

    @Test
    void should_skip_balance_check_for_consignacion_with_zero_balance() {
        ValidationContext context = buildContext(AccountStatus.ACTIVE, BigDecimal.ZERO);
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("1.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }

    private ValidationContext buildContext(AccountStatus status, BigDecimal balance) {
        ValidationContext ctx = new ValidationContext();
        ctx.setAccountValidationResponse(
                new AccountValidationResponse(UUID.randomUUID(), status, balance, "CUENTA_AHORROS"));
        return ctx;
    }

    private CreateTransactionRequest buildRequest(TransactionType type, BigDecimal amount) {
        return new CreateTransactionRequest(UUID.randomUUID(), type, amount);
    }
}
