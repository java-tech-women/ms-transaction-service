package com.System.transaction.domain.validation;

import com.System.transaction.domain.port.in.CreateTransactionRequest;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import com.System.transaction.domain.port.out.ProductValidationPort;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class AccountExistsRule extends TransactionBusinessRule {

    private final ProductValidationPort productValidationPort;

    @Override
    public void validate(CreateTransactionRequest request, ValidationContext context) {
        AccountValidationResponse response = productValidationPort.validate(
                request.accountId(), request.transactionType(), request.amount());
        context.setAccountValidationResponse(response);
        passToNext(request, context);
    }
}
