package ua.obs.reference.infrastructure.audit;

import javax.sql.DataSource;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import ua.obs.messaging.AuditOutboxRelay;
import ua.obs.messaging.AuditOutboxStore;

@Configuration(proxyBeanMethods = false)
class AuditConfiguration {
    @Bean AuditOutboxStore auditOutboxStore(DataSource dataSource, PlatformTransactionManager manager) {
        return new AuditOutboxStore(dataSource, manager, "reference");
    }

    @Bean @ConditionalOnProperty(name = "obs.audit.relay-enabled", havingValue = "true", matchIfMissing = true)
    AuditOutboxRelay auditOutboxRelay(AuditOutboxStore store, KafkaProperties properties,
            @Value("${obs.audit.batch-size:100}") int batchSize, @Value("${obs.audit.publish-timeout-ms:10000}") long timeoutMillis) {
        var config = properties.buildProducerProperties();
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        config.put(ProducerConfig.MAX_IN_FLIGHT_REQUESTS_PER_CONNECTION, 1);
        config.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, timeoutMillis);
        config.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, Math.toIntExact(timeoutMillis));
        config.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, Math.toIntExact(Math.min(5000, timeoutMillis - 100)));
        config.put(ProducerConfig.MAX_REQUEST_SIZE_CONFIG, 131072);
        return new AuditOutboxRelay(store, new KafkaTemplate<>(new DefaultKafkaProducerFactory<String, String>(config)), batchSize, timeoutMillis);
    }
}
