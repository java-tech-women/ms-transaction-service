package com.System.transaction.infrastructure.adapter.out.messaging;

import com.System.transaction.domain.model.Transaction;
import com.System.transaction.domain.port.out.TransactionEventPort;
import com.System.transaction.infrastructure.adapter.out.messaging.dto.TransactionCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class KafkaTransactionEventPublisher implements TransactionEventPort {

    private final KafkaTemplate<String, TransactionCompletedEvent> kafkaTemplate;

    @Value("${kafka.topics.transaction-completed.name}")
    private String topic;

    @Override
    public void publish(Transaction transaction) {
        TransactionCompletedEvent event = TransactionCompletedEvent.builder()
                .transactionId(transaction.getId())
                .accountId(transaction.getAccountId())
                .transactionType(transaction.getTransactionType().name())
                .amount(transaction.getAmount())
                .balanceAfter(transaction.getBalanceAfter())
                .timestamp(transaction.getTimestamp().toString())
                .build();

        kafkaTemplate.send(topic, transaction.getId().toString(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish event for transactionId={}. Error: {}",
                                transaction.getId(), ex.getMessage(), ex);
                        throw new RuntimeException("Kafka publish failed", ex);
                    }
                    log.info("Event published for transactionId={} to topic={}",
                            transaction.getId(), topic);
                });
    }
}
