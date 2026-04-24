package com.System.transaction.domain.model.enums;

public enum TransactionType {
    CONSIGNACION("CREDIT"),
    RETIRO("DEBIT");

    private final String operationType;

    TransactionType(String operationType) {
        this.operationType = operationType;
    }

    public String getOperationType() {
        return operationType;
    }
}
