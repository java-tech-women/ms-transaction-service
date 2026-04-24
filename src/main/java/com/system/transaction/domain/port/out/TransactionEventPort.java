package com.System.transaction.domain.port.out;

import com.System.transaction.domain.model.Transaction;

public interface TransactionEventPort {
    void publish(Transaction transaction);
}
