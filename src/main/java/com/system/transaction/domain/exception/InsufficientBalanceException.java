package com.System.transaction.domain.exception;

import java.math.BigDecimal;

public class InsufficientBalanceException extends RuntimeException {

    public InsufficientBalanceException(BigDecimal available, BigDecimal requested) {
        super(String.format(
            "Saldo insuficiente. Saldo disponible: $%s. Monto solicitado: $%s",
            available, requested));
    }
}
