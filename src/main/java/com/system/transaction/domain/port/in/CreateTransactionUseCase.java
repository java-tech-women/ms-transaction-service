package com.System.transaction.domain.port.in;

import com.System.transaction.domain.model.Transaction;

public interface CreateTransactionUseCase {
    Transaction execute(CreateTransactionRequest request);
}
