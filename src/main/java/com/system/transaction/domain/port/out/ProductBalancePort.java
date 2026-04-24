package com.System.transaction.domain.port.out;

import java.util.UUID;

public interface ProductBalancePort {
    UpdateBalanceResponse updateBalance(UUID accountId, UpdateBalanceRequest request);
}
