package com.System.transaction.domain.validation;

import com.System.transaction.domain.exception.InsufficientBalanceException;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.in.CreateTransactionRequest;

import java.math.BigDecimal;

public class SufficientBalanceRule extends TransactionBusinessRule {

    @Override
    public void validate(CreateTransactionRequest request, ValidationContext context) {
        if (TransactionType.RETIRO.equals(request.transactionType())) {
            BigDecimal currentBalance = context.getAccountValidationResponse().currentBalance();
            if (currentBalance.compareTo(request.amount()) < 0) {
                throw new InsufficientBalanceException(currentBalance, request.amount());
            }
        }
        passToNext(request, context);
    }
}
