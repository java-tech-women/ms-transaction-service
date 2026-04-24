package com.System.transaction.domain.model.factory;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionFactoryTest {

    private TransactionFactory factory;
    private UUID accountId;
    private BigDecimal amount;

    @BeforeEach
    void setUp() {
        factory = new TransactionFactory(
                new ConsignacionTransactionCreator(),
                new RetiroTransactionCreator()
        );
        accountId = UUID.randomUUID();
        amount = new BigDecimal("200.00");
    }

    @Test
    void should_create_consignacion_with_pending_status() {
        Transaction t = factory.create(TransactionType.CONSIGNACION, accountId, amount);

        assertThat(t.getTransactionType()).isEqualTo(TransactionType.CONSIGNACION);
        assertThat(t.getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(t.getAmount()).isEqualByComparingTo("200.00");
        assertThat(t.getAccountId()).isEqualTo(accountId);
        assertThat(t.getId()).isNotNull();
        assertThat(t.getTimestamp()).isNotNull();
        assertThat(t.getBalanceBefore()).isNull();
        assertThat(t.getBalanceAfter()).isNull();
    }

    @Test
    void should_create_retiro_with_pending_status() {
        Transaction t = factory.create(TransactionType.RETIRO, accountId, amount);

        assertThat(t.getTransactionType()).isEqualTo(TransactionType.RETIRO);
        assertThat(t.getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(t.getAmount()).isEqualByComparingTo("200.00");
    }

    @Test
    void should_generate_unique_ids_for_each_transaction() {
        Transaction t1 = factory.create(TransactionType.CONSIGNACION, accountId, amount);
        Transaction t2 = factory.create(TransactionType.CONSIGNACION, accountId, amount);

        assertThat(t1.getId()).isNotEqualTo(t2.getId());
    }

    @Test
    void should_preserve_account_id_and_amount() {
        Transaction t = factory.create(TransactionType.RETIRO, accountId, new BigDecimal("150.50"));

        assertThat(t.getAccountId()).isEqualTo(accountId);
        assertThat(t.getAmount()).isEqualByComparingTo("150.50");
    }

    @Test
    void should_throw_when_type_is_null() {
        assertThatThrownBy(() -> factory.create(null, accountId, amount))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
