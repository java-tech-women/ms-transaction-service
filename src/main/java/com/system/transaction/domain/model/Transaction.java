package com.System.transaction.domain.model;

import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Transaction {

    private UUID id;
    private UUID accountId;
    private TransactionType transactionType;
    private BigDecimal amount;
    private BigDecimal balanceBefore;
    private BigDecimal balanceAfter;
    private TransactionStatus status;
    private String requestPayload;
    private String responsePayload;
    private LocalDateTime timestamp;

    public void complete(BigDecimal balanceBefore, BigDecimal balanceAfter,
                         String requestPayload, String responsePayload) {
        this.status = TransactionStatus.COMPLETED;
        this.balanceBefore = balanceBefore;
        this.balanceAfter = balanceAfter;
        this.requestPayload = requestPayload;
        this.responsePayload = responsePayload;
    }

    public void fail() {
        this.status = TransactionStatus.FAILED;
    }

    public void setBalanceBefore(BigDecimal balanceBefore) {
        this.balanceBefore = balanceBefore;
    }
}
