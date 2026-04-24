package com.System.transaction.infrastructure.config;

import com.System.transaction.infrastructure.adapter.out.messaging.dto.TransactionCompletedEvent;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class KafkaProducerConfig {

    @Value("${kafka.topics.transaction-completed.name}")
    private String transactionCompletedTopic;

    @Value("${kafka.topics.transaction-completed.partitions:3}")
    private int partitions;

    @Value("${kafka.topics.transaction-completed.replicas:1}")
    private short replicas;

    @Bean
    public NewTopics kafkaTopics() {
        return new NewTopics(
                TopicBuilder.name(transactionCompletedTopic)
                        .partitions(partitions)
                        .replicas(replicas)
                        .build()
        );
    }

    @Bean
    public ProducerFactory<String, TransactionCompletedEvent> producerFactory(
            KafkaProperties kafkaProperties) {
        Map<String, Object> config = new HashMap<>(kafkaProperties.buildProducerProperties(null));
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        config.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    public KafkaTemplate<String, TransactionCompletedEvent> kafkaTemplate(
            ProducerFactory<String, TransactionCompletedEvent> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }
}
