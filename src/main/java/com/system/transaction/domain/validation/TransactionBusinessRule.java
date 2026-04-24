package com.System.transaction.domain.validation;

import com.System.transaction.domain.port.in.CreateTransactionRequest;

public abstract class TransactionBusinessRule {

    private TransactionBusinessRule next;

    public TransactionBusinessRule setNext(TransactionBusinessRule next) {
        this.next = next;
        return next;
    }

    public abstract void validate(CreateTransactionRequest request, ValidationContext context);

    protected void passToNext(CreateTransactionRequest request, ValidationContext context) {
        if (next != null) {
            next.validate(request, context);
        }
    }
}
