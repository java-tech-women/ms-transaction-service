package com.System.transaction.domain.model.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionTypeTest {

    @Test
    void consignacion_debería_mapear_a_CREDIT() {
        assertThat(TransactionType.CONSIGNACION.getOperationType()).isEqualTo("CREDIT");
    }

    @Test
    void retiro_debería_mapear_a_DEBIT() {
        assertThat(TransactionType.RETIRO.getOperationType()).isEqualTo("DEBIT");
    }
}
