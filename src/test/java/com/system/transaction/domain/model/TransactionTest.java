package com.System.transaction.domain.model;

import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionTest {

    @Test
    void should_create_transaction_with_correct_initial_values() {
        Transaction t = Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .transactionType(TransactionType.CONSIGNACION)
                .amount(new BigDecimal("200.00"))
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();

        assertThat(t.getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(t.getBalanceBefore()).isNull();
        assertThat(t.getBalanceAfter()).isNull();
        assertThat(t.getRequestPayload()).isNull();
        assertThat(t.getResponsePayload()).isNull();
    }

    @Test
    void should_complete_transaction_with_balances_and_payloads() {
        Transaction t = Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .transactionType(TransactionType.RETIRO)
                .amount(new BigDecimal("100.00"))
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();

        t.complete(new BigDecimal("500.00"), new BigDecimal("400.00"), "{req}", "{res}");

        assertThat(t.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(t.getBalanceBefore()).isEqualByComparingTo("500.00");
        assertThat(t.getBalanceAfter()).isEqualByComparingTo("400.00");
        assertThat(t.getRequestPayload()).isEqualTo("{req}");
        assertThat(t.getResponsePayload()).isEqualTo("{res}");
    }

    @Test
    void should_mark_transaction_as_failed() {
        Transaction t = Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .transactionType(TransactionType.CONSIGNACION)
                .amount(new BigDecimal("200.00"))
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();

        t.fail();

        assertThat(t.getStatus()).isEqualTo(TransactionStatus.FAILED);
    }

    @Test
    void should_set_balance_before() {
        Transaction t = Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .transactionType(TransactionType.CONSIGNACION)
                .amount(new BigDecimal("100.00"))
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();

        t.setBalanceBefore(new BigDecimal("300.00"));

        assertThat(t.getBalanceBefore()).isEqualByComparingTo("300.00");
    }
}
