package com.System.transaction.infrastructure.mapper;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.infrastructure.adapter.in.rest.generated.model.TransactionResponse;
import com.System.transaction.infrastructure.adapter.out.persistence.TransactionJpaEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SpringExtension.class)
@SpringBootTest(classes = {TransactionMapperImpl.class})
class TransactionMapperTest {

    @Autowired
    private TransactionMapper mapper;

    @Test
    void debería_mapear_domain_a_entity_y_viceversa() {
        Transaction domain = buildCompletedTransaction();

        TransactionJpaEntity entity = mapper.toEntity(domain);
        Transaction restored = mapper.toDomain(entity);

        assertThat(restored.getId()).isEqualTo(domain.getId());
        assertThat(restored.getStatus()).isEqualTo(domain.getStatus());
        assertThat(restored.getBalanceAfter()).isEqualByComparingTo(domain.getBalanceAfter());
        assertThat(restored.getTransactionType()).isEqualTo(domain.getTransactionType());
        assertThat(restored.getAmount()).isEqualByComparingTo(domain.getAmount());
    }

    @Test
    void debería_mapear_domain_a_response_dto() {
        Transaction domain = buildCompletedTransaction();

        TransactionResponse response = mapper.toResponse(domain);

        assertThat(response.getId()).isEqualTo(domain.getId());
        assertThat(response.getStatus().getValue()).isEqualTo(domain.getStatus().name());
        assertThat(response.getBalanceAfter()).isEqualTo(domain.getBalanceAfter().doubleValue());
        assertThat(response.getTransactionType().getValue()).isEqualTo(domain.getTransactionType().name());
        assertThat(response.getTimestamp()).isNotNull();
    }

    private Transaction buildCompletedTransaction() {
        Transaction t = Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .transactionType(TransactionType.CONSIGNACION)
                .amount(new BigDecimal("200.00"))
                .status(TransactionStatus.COMPLETED)
                .timestamp(LocalDateTime.now())
                .build();
        t.complete(new BigDecimal("500.00"), new BigDecimal("700.00"),
                "{\"amount\":200.00}", "{\"newBalance\":700.00}");
        return t;
    }
}
