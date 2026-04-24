package com.System.transaction.domain.port.in;

import com.System.transaction.domain.model.Transaction;

import java.util.List;
import java.util.UUID;

public interface GetTransactionsByAccountUseCase {
    List<Transaction> execute(UUID accountId);
}
