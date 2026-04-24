package com.System.transaction.domain.port.in;

import com.System.transaction.domain.model.enums.TransactionType;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateTransactionRequest(
        UUID accountId,
        TransactionType transactionType,
        BigDecimal amount
) {}
