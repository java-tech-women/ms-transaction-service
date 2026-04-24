package com.System.transaction.infrastructure.adapter.out.messaging;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.model.enums.TransactionStatus;
import com.System.transaction.domain.model.enums.TransactionType;
import com.System.transaction.infrastructure.adapter.out.messaging.dto.TransactionCompletedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KafkaTransactionEventPublisherTest {

    @Mock
    private KafkaTemplate<String, TransactionCompletedEvent> kafkaTemplate;

    @InjectMocks
    private KafkaTransactionEventPublisher publisher;

    private static final String TOPIC = "transaction.completed";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(publisher, "topic", TOPIC);
    }

    @Test
    @SuppressWarnings("unchecked")
    void debería_publicar_evento_con_datos_correctos() {
        Transaction transaction = buildCompletedTransaction();
        SendResult<String, TransactionCompletedEvent> sendResult = mock(SendResult.class);
        when(kafkaTemplate.send(any(), any(), any()))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        assertThatNoException().isThrownBy(() -> publisher.publish(transaction));

        ArgumentCaptor<TransactionCompletedEvent> eventCaptor = ArgumentCaptor.forClass(TransactionCompletedEvent.class);
        verify(kafkaTemplate).send(eq(TOPIC), eq(transaction.getId().toString()), eventCaptor.capture());

        TransactionCompletedEvent captured = eventCaptor.getValue();
        assertThat(captured.getTransactionId()).isEqualTo(transaction.getId());
        assertThat(captured.getAccountId()).isEqualTo(transaction.getAccountId());
        assertThat(captured.getTransactionType()).isEqualTo(TransactionType.CONSIGNACION.name());
        assertThat(captured.getAmount()).isEqualByComparingTo(transaction.getAmount());
        assertThat(captured.getBalanceAfter()).isEqualByComparingTo(transaction.getBalanceAfter());
    }

    @Test
    void debería_continuar_sin_excepción_cuando_kafka_falla_en_callback() {
        Transaction transaction = buildCompletedTransaction();
        when(kafkaTemplate.send(any(), any(), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Kafka broker down")));

        assertThatNoException().isThrownBy(() -> publisher.publish(transaction));

        verify(kafkaTemplate).send(eq(TOPIC), eq(transaction.getId().toString()), any(TransactionCompletedEvent.class));
    }

    private Transaction buildCompletedTransaction() {
        UUID id = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Transaction t = Transaction.builder()
                .id(id)
                .accountId(accountId)
                .transactionType(TransactionType.CONSIGNACION)
                .amount(new BigDecimal("300.00"))
                .status(TransactionStatus.PENDING)
                .timestamp(LocalDateTime.now())
                .build();
        t.complete(new BigDecimal("500.00"), new BigDecimal("800.00"),
                "{\"amount\":300.00}", "{\"newBalance\":800.00}");
        return t;
    }
}
