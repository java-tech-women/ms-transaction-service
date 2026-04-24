package com.System.transaction.domain.model.factory;

import com.System.transaction.domain.model.Transaction;

import java.math.BigDecimal;
import java.util.UUID;

public interface TransactionCreator {
    Transaction create(UUID accountId, BigDecimal amount);
}
