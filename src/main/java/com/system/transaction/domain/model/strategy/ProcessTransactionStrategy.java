package com.System.transaction.domain.model.strategy;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import com.System.transaction.domain.port.out.UpdateBalanceResponse;

public interface ProcessTransactionStrategy {
    UpdateBalanceResponse execute(Transaction transaction, AccountValidationResponse validationResponse);
    boolean supports(TransactionType type);
}
