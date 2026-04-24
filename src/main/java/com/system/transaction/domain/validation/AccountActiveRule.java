package com.System.transaction.domain.validation;

import com.System.transaction.domain.exception.AccountInactiveException;
import com.System.transaction.domain.model.enums.AccountStatus;
import com.System.transaction.domain.port.in.CreateTransactionRequest;

public class AccountActiveRule extends TransactionBusinessRule {

    @Override
    public void validate(CreateTransactionRequest request, ValidationContext context) {
        AccountStatus status = context.getAccountValidationResponse().status();
        if (AccountStatus.ACTIVE != status) {
            throw new AccountInactiveException(status.name());
        }
        passToNext(request, context);
    }
}
