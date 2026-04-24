package com.System.transaction.domain.port.out;

import java.math.BigDecimal;
import java.util.UUID;

public record UpdateBalanceResponse(
        UUID accountId,
        String accountNumber,
        BigDecimal balance,
        String updatedAt
) {}
