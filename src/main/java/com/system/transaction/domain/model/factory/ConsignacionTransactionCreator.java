package com.System.transaction.domain.model.factory;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public class ConsignacionTransactionCreator implements TransactionCreator {

    @Override
    public Transaction create(UUID accountId, BigDecimal amount) {
        return Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(accountId)
                .transactionType(TransactionType.CONSIGNACION)
                .amount(amount)
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();
    }
}
