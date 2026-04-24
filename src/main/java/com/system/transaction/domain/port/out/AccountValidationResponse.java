package com.System.transaction.domain.port.out;

import com.System.transaction.domain.model.enums.AccountStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record AccountValidationResponse(
        UUID accountId,
        AccountStatus status,
        BigDecimal currentBalance,
        String accountType
) {}
