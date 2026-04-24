package com.System.transaction.domain.model.strategy;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.domain.port.out.AccountValidationResponse;
import com.System.transaction.domain.port.out.ProductBalancePort;
import com.System.transaction.domain.port.out.UpdateBalanceRequest;
import com.System.transaction.domain.port.out.UpdateBalanceResponse;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ConsignacionStrategy implements ProcessTransactionStrategy {

    private final ProductBalancePort productBalancePort;

    @Override
    public UpdateBalanceResponse execute(Transaction transaction, AccountValidationResponse validationResponse) {
        UpdateBalanceRequest request = new UpdateBalanceRequest(transaction.getAmount(), "CREDIT");
        return productBalancePort.updateBalance(transaction.getAccountId(), request);
    }

    @Override
    public boolean supports(TransactionType type) {
        return TransactionType.CONSIGNACION.equals(type);
    }
}
