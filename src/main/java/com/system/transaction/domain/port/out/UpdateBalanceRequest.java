package com.System.transaction.domain.port.out;

import java.math.BigDecimal;

public record UpdateBalanceRequest(
        BigDecimal amount,
        String operationType
) {}
