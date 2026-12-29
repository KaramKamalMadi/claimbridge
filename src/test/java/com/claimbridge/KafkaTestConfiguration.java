package com.claimbridge;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.kafka.KafkaContainer;

@TestConfiguration(proxyBeanMethods = false)
public class KafkaTestConfiguration {

    @Bean
    KafkaContainer kafka() {
        return new KafkaContainer("apache/kafka:4.4.0");
    }

    @Bean
    DynamicPropertyRegistrar kafkaBrokers(KafkaContainer kafka) {
        return registry -> registry.add("camel.component.kafka.brokers", kafka::getBootstrapServers);
    }
}
