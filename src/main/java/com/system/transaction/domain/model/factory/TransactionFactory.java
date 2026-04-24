package com.System.transaction.domain.model.factory;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionType;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public class TransactionFactory {

    private final Map<TransactionType, TransactionCreator> creators;

    public TransactionFactory(ConsignacionTransactionCreator consignacion,
                               RetiroTransactionCreator retiro) {
        this.creators = Map.of(
                TransactionType.CONSIGNACION, consignacion,
                TransactionType.RETIRO, retiro
        );
    }

    public Transaction create(TransactionType type, UUID accountId, BigDecimal amount) {
        if (type == null) {
            throw new IllegalArgumentException("Transaction type must not be null");
        }
        TransactionCreator creator = creators.get(type);
        if (creator == null) {
            throw new IllegalArgumentException("No creator registered for type: " + type);
        }
        return creator.create(accountId, amount);
    }
}
