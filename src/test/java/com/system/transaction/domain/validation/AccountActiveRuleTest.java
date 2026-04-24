package com.System.transaction.domain.validation;

import com.System.transaction.domain.exception.AccountInactiveException;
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

class AccountActiveRuleTest {

    private AccountActiveRule rule;

    @BeforeEach
    void setUp() {
        rule = new AccountActiveRule();
    }

    @Test
    void should_pass_when_account_is_ACTIVE() {
        ValidationContext context = buildContext(AccountStatus.ACTIVE, new BigDecimal("500.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        assertThatNoException().isThrownBy(() -> rule.validate(request, context));
    }

    @Test
    void should_throw_AccountInactiveException_when_account_is_INACTIVE() {
        ValidationContext context = buildContext(AccountStatus.INACTIVE, new BigDecimal("500.00"));
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        assertThatThrownBy(() -> rule.validate(request, context))
                .isInstanceOf(AccountInactiveException.class)
                .hasMessageContaining("INACTIVE");
    }

    @Test
    void should_throw_AccountInactiveException_when_account_is_CANCELLED() {
        ValidationContext context = buildContext(AccountStatus.CANCELLED, BigDecimal.ZERO);
        CreateTransactionRequest request = buildRequest(TransactionType.CONSIGNACION, new BigDecimal("100.00"));

        assertThatThrownBy(() -> rule.validate(request, context))
                .isInstanceOf(AccountInactiveException.class)
                .hasMessageContaining("CANCELLED");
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
