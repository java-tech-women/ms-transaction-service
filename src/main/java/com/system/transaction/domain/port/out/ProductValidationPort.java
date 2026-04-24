package com.System.transaction.domain.port.out;

import com.System.transaction.domain.model.enums.TransactionType;

import java.math.BigDecimal;
import java.util.UUID;

public interface ProductValidationPort {
    AccountValidationResponse validate(UUID accountId, TransactionType transactionType, BigDecimal amount);
}
