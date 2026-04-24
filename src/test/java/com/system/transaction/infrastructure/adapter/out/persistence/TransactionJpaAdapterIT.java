package com.System.transaction.infrastructure.adapter.out.persistence;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.infrastructure.mapper.TransactionMapperImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.liquibase.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(TransactionMapperImpl.class)
class TransactionJpaAdapterIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("transaction_db_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private TransactionJpaRepository jpaRepository;

    @Autowired
    private TransactionMapperImpl mapper;

    private TransactionJpaAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new TransactionJpaAdapter(jpaRepository, mapper);
    }

    @Test
    void debería_guardar_y_recuperar_transaction_por_id() {
        Transaction transaction = buildPendingTransaction(UUID.randomUUID());
        Transaction saved = adapter.save(transaction);

        Optional<Transaction> found = adapter.findById(saved.getId());

        assertThat(found).isPresent();
        assertThat(found.get().getStatus()).isEqualTo(TransactionStatus.PENDING);
        assertThat(found.get().getAmount()).isEqualByComparingTo("200.00");
    }

    @Test
    void debería_retornar_lista_ordenada_por_timestamp_desc() {
        UUID accountId = UUID.randomUUID();
        adapter.save(buildTransactionForAccount(accountId, LocalDateTime.now().minusHours(2)));
        adapter.save(buildTransactionForAccount(accountId, LocalDateTime.now().minusHours(1)));
        adapter.save(buildTransactionForAccount(accountId, LocalDateTime.now()));

        List<Transaction> result = adapter.findByAccountId(accountId);

        assertThat(result).hasSize(3);
        assertThat(result.get(0).getTimestamp()).isAfterOrEqualTo(result.get(1).getTimestamp());
    }

    @Test
    void debería_retornar_lista_vacía_para_cuenta_sin_transacciones() {
        List<Transaction> result = adapter.findByAccountId(UUID.randomUUID());
        assertThat(result).isEmpty();
    }

    private Transaction buildPendingTransaction(UUID accountId) {
        return Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(accountId)
                .transactionType(TransactionType.CONSIGNACION)
                .amount(new BigDecimal("200.00"))
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();
    }

    private Transaction buildTransactionForAccount(UUID accountId, LocalDateTime timestamp) {
        return Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(accountId)
                .transactionType(TransactionType.CONSIGNACION)
                .amount(new BigDecimal("100.00"))
                .status(TransactionStatus.COMPLETED)
                .timestamp(timestamp)
                .build();
    }
}
