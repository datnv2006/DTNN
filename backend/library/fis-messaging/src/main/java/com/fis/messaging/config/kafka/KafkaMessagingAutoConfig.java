package com.fis.messaging.config.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.util.ApplicationContextUtils;
import com.fis.messaging.config.properties.MessagingProperties;
import com.fis.messaging.constants.KafkaBeanNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.config.SaslConfigs;
import org.apache.kafka.common.config.SslConfigs;
import org.apache.kafka.common.config.TopicConfig;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.*;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.*;

/**
 * Auto-configuration for Kafka producers and consumers across multiple connections.
 *
 * @author Phuc Vu Minh
 * @since 14/09/2025
 */
@Slf4j
@AutoConfiguration
@RequiredArgsConstructor
@ConditionalOnClass({KafkaTemplate.class, ProducerFactory.class})
public class KafkaMessagingAutoConfig {
    
    private final MessagingProperties properties;
    private final ObjectProvider<ObjectMapper> objectMapperProvider;
    
    // region Producer Side
    
    /**
     * Build producer factories for all configured Kafka connections.
     */
    @Bean(KafkaBeanNames.KAFKA_PRODUCER_FACTORIES)
    public Map<String, ProducerFactory<String, Object>> kafkaProducerFactories() {
        Map<String, ProducerFactory<String, Object>> factories = new LinkedHashMap<>();
        for (Map.Entry<String, MessagingProperties.Kafka> e : properties.getKafka().entrySet()) {
            String id = e.getKey();
            MessagingProperties.Kafka kafkaProps = e.getValue();
            MessagingProperties.Kafka.Producer producerProps = kafkaProps.getProducer();
            
            if (producerProps == null || !producerProps.isEnabled()) {
                log.info("Skip Kafka ProducerFactory [{}]: producer.enabled=false", id);
                continue;
            }
            
            Map<String, Object> cfg = buildProducerConfig(kafkaProps);
            
            boolean useAppMapper = Boolean.TRUE.equals(producerProps.getUseObjectMapper())
                    && isJsonSerializer(producerProps.getValueSerializer());
            if (useAppMapper) {
                stripJsonSerializerConfigForSupplier(cfg);
            }
            
            DefaultKafkaProducerFactory<String, Object> pf = new DefaultKafkaProducerFactory<>(cfg);
            if (useAppMapper) {
                maybeUseAppObjectMapperForProducer(pf, producerProps);
            }
            
            log.info("Created Kafka ProducerFactory [{}] with bootstrap servers: {}", id, kafkaProps.getBootstrapServers());
            
            factories.put(id, pf);
        }
        return factories;
    }
    
    /**
     * Exposes the default {@link ProducerFactory} chosen from the built factories.
     */
    @Primary
    @Bean(KafkaBeanNames.DEFAULT_KAFKA_PRODUCER_FACTORY)
    public ProducerFactory<String, Object> kafkaProducerFactory(
            @Qualifier(KafkaBeanNames.KAFKA_PRODUCER_FACTORIES) Map<String, ProducerFactory<String, Object>> factories) {
        return resolveDefault(factories);
    }
    
    /**
     * Build {@link KafkaTemplate}s for all configured Kafka connections.
     */
    @Bean(KafkaBeanNames.KAFKA_TEMPLATES)
    public Map<String, KafkaTemplate<String, Object>> kafkaTemplates(
            @Qualifier(KafkaBeanNames.KAFKA_PRODUCER_FACTORIES) Map<String, ProducerFactory<String, Object>> factories) {
        Map<String, KafkaTemplate<String, Object>> templates = new LinkedHashMap<>();
        for (Map.Entry<String, ProducerFactory<String, Object>> e : factories.entrySet()) {
            String id = e.getKey();
            KafkaTemplate<String, Object> kt = new KafkaTemplate<>(e.getValue());
            templates.put(id, kt);
        }
        return templates;
    }
    
    /**
     * Exposes the default {@link KafkaTemplate} chosen from the built templates.
     */
    @Primary
    @Bean(KafkaBeanNames.DEFAULT_KAFKA_TEMPLATE)
    public KafkaTemplate<String, Object> kafkaTemplate(
            @Qualifier(KafkaBeanNames.KAFKA_TEMPLATES) Map<String, KafkaTemplate<String, Object>> templates) {
        return resolveDefault(templates);
    }
    
    // endregion
    
    // region Consumer Side - Generic Object
    
    /**
     * Build consumer factories for all configured Kafka connections.
     */
    @Bean(KafkaBeanNames.KAFKA_CONSUMER_FACTORIES)
    public Map<String, ConsumerFactory<String, Object>> kafkaConsumerFactories() {
        Map<String, ConsumerFactory<String, Object>> factories = new LinkedHashMap<>();
        for (Map.Entry<String, MessagingProperties.Kafka> e : properties.getKafka().entrySet()) {
            String id = e.getKey();
            MessagingProperties.Kafka kafkaProps = e.getValue();
            MessagingProperties.Kafka.Consumer consumerProps = kafkaProps.getConsumer();
            
            if (consumerProps == null || !consumerProps.isEnabled()) {
                log.info("Skip Kafka ConsumerFactory [{}]: consumer.enabled=false", id);
                continue;
            }
            
            Map<String, Object> cfg = buildConsumerConfig(kafkaProps);
            
            boolean useAppMapper = Boolean.TRUE.equals(consumerProps.getUseObjectMapper())
                    && isJsonDeserializer(consumerProps.getValueDeserializer());
            if (useAppMapper) {
                stripJsonDeserializerConfigForInstance(cfg);
            }
            
            DefaultKafkaConsumerFactory<String, Object> cf = new DefaultKafkaConsumerFactory<>(cfg);
            if (useAppMapper) {
                maybeUseAppObjectMapperForConsumer(cf, kafkaProps);
            }
            
            log.info("Created Kafka ConsumerFactory [{}] with bootstrap servers: {}", id, kafkaProps.getBootstrapServers());
            
            factories.put(id, cf);
        }
        return factories;
    }
    
    /**
     * Exposes the default {@link ConsumerFactory} chosen from the built factories.
     */
    @Primary
    @Bean(KafkaBeanNames.DEFAULT_KAFKA_CONSUMER_FACTORY)
    public ConsumerFactory<String, Object> kafkaConsumerFactory(
            @Qualifier(KafkaBeanNames.KAFKA_CONSUMER_FACTORIES) Map<String, ConsumerFactory<String, Object>> factories) {
        return resolveDefault(factories);
    }
    
    /**
     * Build listener container factories for all configured Kafka connections.
     */
    @Bean(KafkaBeanNames.KAFKA_LISTENER_CONTAINER_FACTORIES)
    public Map<String, ConcurrentKafkaListenerContainerFactory<String, Object>> kafkaListenerContainerFactories(
            @Qualifier(KafkaBeanNames.KAFKA_CONSUMER_FACTORIES) Map<String, ConsumerFactory<String, Object>> factories) {
        Map<String, ConcurrentKafkaListenerContainerFactory<String, Object>> containerFactories = new LinkedHashMap<>();
        for (Map.Entry<String, ConsumerFactory<String, Object>> e : factories.entrySet()) {
            String id = e.getKey();
            
            ConcurrentKafkaListenerContainerFactory<String, Object> lcf = new ConcurrentKafkaListenerContainerFactory<>();
            lcf.setConsumerFactory(e.getValue());
            
            applyListenerOptions(lcf, properties.getKafka().get(id));
            
            containerFactories.put(id, lcf);
        }
        
        return containerFactories;
    }
    
    /**
     * Exposes the default {@link ConcurrentKafkaListenerContainerFactory} chosen from the built factories.
     */
    @Primary
    @Bean(KafkaBeanNames.DEFAULT_KAFKA_LISTENER_CONTAINER_FACTORY)
    public ConcurrentKafkaListenerContainerFactory<String, Object> kafkaListenerContainerFactory(
            @Qualifier(KafkaBeanNames.KAFKA_LISTENER_CONTAINER_FACTORIES)
            Map<String, ConcurrentKafkaListenerContainerFactory<String, Object>> factories) {
        return resolveDefault(factories);
    }
    
    // endregion
    
    // region Consumer Side – String & byte[] Specializations
    
    /**
     * Build {@link ConcurrentKafkaListenerContainerFactory} specialized for String values.
     */
    @Bean(KafkaBeanNames.KAFKA_STRING_LISTENER_CONTAINER_FACTORIES)
    public Map<String, ConcurrentKafkaListenerContainerFactory<String, String>> kafkaStringListenerContainerFactories() {
        Map<String, ConcurrentKafkaListenerContainerFactory<String, String>> out = new LinkedHashMap<>();
        
        for (Map.Entry<String, MessagingProperties.Kafka> e : properties.getKafka().entrySet()) {
            String id = e.getKey();
            MessagingProperties.Kafka conn = e.getValue();
            MessagingProperties.Kafka.Consumer c = conn.getConsumer();
            if (c == null || !c.isEnabled()) {
                log.info("Skip String LCF for [{}]: consumer.enabled=false", id);
                continue;
            }
            
            ConsumerFactory<String, String> cf = new DefaultKafkaConsumerFactory<>(buildConsumerConfigForString(conn));
            ConcurrentKafkaListenerContainerFactory<String, String> lcf = new ConcurrentKafkaListenerContainerFactory<>();
            lcf.setConsumerFactory(cf);
            
            applyListenerOptions(lcf, properties.getKafka().get(id));
            
            out.put(id, lcf);
        }
        return out;
    }
    
    /**
     * Expose default String {@link ConcurrentKafkaListenerContainerFactory}.
     */
    @Primary
    @Bean(KafkaBeanNames.DEFAULT_KAFKA_STRING_LISTENER_CONTAINER_FACTORY)
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaStringListenerContainerFactory(
            @Qualifier(KafkaBeanNames.KAFKA_STRING_LISTENER_CONTAINER_FACTORIES)
            Map<String, ConcurrentKafkaListenerContainerFactory<String, String>> factories) {
        return resolveDefault(factories);
    }
    
    /**
     * Build {@link ConcurrentKafkaListenerContainerFactory} specialized for byte[] values.
     */
    @Bean(KafkaBeanNames.KAFKA_BYTES_LISTENER_CONTAINER_FACTORIES)
    public Map<String, ConcurrentKafkaListenerContainerFactory<String, byte[]>> kafkaBytesListenerContainerFactories() {
        Map<String, ConcurrentKafkaListenerContainerFactory<String, byte[]>> out = new LinkedHashMap<>();
        
        for (Map.Entry<String, MessagingProperties.Kafka> e : properties.getKafka().entrySet()) {
            String id = e.getKey();
            MessagingProperties.Kafka conn = e.getValue();
            MessagingProperties.Kafka.Consumer c = conn.getConsumer();
            if (c == null || !c.isEnabled()) {
                log.info("Skip bytes LCF for [{}]: consumer.enabled=false", id);
                continue;
            }
            
            ConsumerFactory<String, byte[]> cf = new DefaultKafkaConsumerFactory<>(buildConsumerConfigForBytes(conn));
            ConcurrentKafkaListenerContainerFactory<String, byte[]> lcf = new ConcurrentKafkaListenerContainerFactory<>();
            lcf.setConsumerFactory(cf);
            
            applyListenerOptions(lcf, properties.getKafka().get(id));
            
            out.put(id, lcf);
        }
        return out;
    }
    
    /**
     * Expose default byte[] {@link ConcurrentKafkaListenerContainerFactory}.
     */
    @Primary
    @Bean(KafkaBeanNames.DEFAULT_KAFKA_BYTES_LISTENER_CONTAINER_FACTORY)
    public ConcurrentKafkaListenerContainerFactory<String, byte[]> kafkaBytesListenerContainerFactory(
            @Qualifier(KafkaBeanNames.KAFKA_BYTES_LISTENER_CONTAINER_FACTORIES)
            Map<String, ConcurrentKafkaListenerContainerFactory<String, byte[]>> factories) {
        return resolveDefault(factories);
    }
    
    // endregion
    
    // region Admin Side
    
    /**
     * Build {@link KafkaAdmin}s for all configured Kafka connections.
     */
    @Bean(KafkaBeanNames.KAFKA_ADMINS)
    public Map<String, KafkaAdmin> kafkaAdmins() {
        Map<String, KafkaAdmin> admins = new LinkedHashMap<>();
        for (Map.Entry<String, MessagingProperties.Kafka> e : properties.getKafka().entrySet()) {
            String id = e.getKey();
            MessagingProperties.Kafka conn = e.getValue();
            Map<String, Object> cfg = buildAdminConfig(conn);
            KafkaAdmin admin = new KafkaAdmin(cfg);
            admins.put(id, admin);
            log.info("Created KafkaAdmin [{}] with bootstrap servers: {}", id, conn.getBootstrapServers());
        }
        return admins;
    }
    
    /**
     * Expose the default {@link KafkaAdmin} selected from built clients.
     */
    @Primary
    @Bean(KafkaBeanNames.DEFAULT_KAFKA_ADMIN)
    public KafkaAdmin kafkaAdmin(
            @Qualifier(KafkaBeanNames.KAFKA_ADMINS) Map<String, KafkaAdmin> admins) {
        return resolveDefault(admins);
    }
    
    /**
     * Build {@link AdminClient} beans for all configured connections.
     */
    @Bean(KafkaBeanNames.KAFKA_ADMIN_CLIENTS)
    public Map<String, AdminClient> kafkaAdminClients() {
        Map<String, AdminClient> map = new LinkedHashMap<>();
        if (CollectionUtils.isEmpty(properties.getKafka())) {
            return map;
        }
        for (Map.Entry<String, MessagingProperties.Kafka> e : properties.getKafka().entrySet()) {
            String id = e.getKey();
            MessagingProperties.Kafka conn = e.getValue();
            
            if (!conn.isAdminClientEnabled()) {
                log.info("Skip AdminClient [{}]: adminEnabled=false", id);
                continue;
            }
            
            Map<String, Object> cfg = buildAdminConfig(conn);
            AdminClient client = AdminClient.create(cfg);
            map.put(id, client);
            log.info("Created AdminClient [{}] -> {}", id, conn.getBootstrapServers());
        }
        return map;
    }
    
    /**
     * Expose the default {@link AdminClient} selected from built clients.
     */
    @Primary
    @Bean(KafkaBeanNames.DEFAULT_KAFKA_ADMIN_CLIENT)
    public AdminClient kafkaAdminClient(
            @Qualifier(KafkaBeanNames.KAFKA_ADMIN_CLIENTS) Map<String, AdminClient> clients) {
        return resolveDefault(clients);
    }
    
    /**
     * Optionally create or modify declared topics after the application is ready.
     * Uses the per-connection {@link KafkaAdmin} beans.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void createOrModifyTopicsOnStartup() {
        for (Map.Entry<String, MessagingProperties.Kafka> e : properties.getKafka().entrySet()) {
            createOrModifyTopics(e.getKey(), e.getValue());
        }
    }

    private void createOrModifyTopics(String id, MessagingProperties.Kafka k) {
        if (!k.isCreateTopicsOnStartup()) {
            return;
        }
        if (k.getTopics() == null || k.getTopics().isEmpty()) {
            // Tên topic có dấu chấm khai trần (`dtnn.x.y:`) bị Spring tách thành đường dẫn lồng nhau
            // -> map topics RỖNG, không tạo gì mà không báo (DEV chạy 1 partition tới 14/10/2026).
            // Phải viết dạng `"[dtnn.x.y]":`.
            log.warn("[messaging] Kafka[{}]: create-topics-on-startup=true nhưng không bind được topic nào"
                    + " — tên topic có dấu chấm phải viết dạng \"[ten.topic]\":", id);
            return;
        }
        KafkaAdmin admin = resolveKafkaAdmin(id);
        if (admin == null) {
            log.warn("[messaging] Kafka[{}]: KafkaAdmin not found -> skip.", id);
            return;
        }
        List<NewTopic> topics = buildNewTopicsForKafka(k);
        if (topics.isEmpty()) {
            return;
        }
        try {
            admin.createOrModifyTopics(topics.toArray(NewTopic[]::new));
            log.info("[messaging] Kafka[{}]: createOrModify applied for {} topic(s).", id, topics.size());
        } catch (Exception ex) {
            log.error("[messaging] Kafka[{}]: createOrModify failed: {}", id, ex.getMessage(), ex);
        }
    }

    // endregion
    
    // region Internals
    
    /**
     * Build KafkaAdmin config using shared security helpers.
     */
    private Map<String, Object> buildAdminConfig(MessagingProperties.Kafka props) {
        Map<String, Object> cfg = new HashMap<>();
        cfg.put(CommonClientConfigs.BOOTSTRAP_SERVERS_CONFIG, props.getBootstrapServers());
        cfg.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, props.getSecurityProtocol().name());
        applySecurity(cfg, props);
        return cfg;
    }
    
    /**
     * Resolve the KafkaAdmin by connection id.
     */
    @SuppressWarnings("unchecked")
    private KafkaAdmin resolveKafkaAdmin(String id) {
        Map<String, KafkaAdmin> beans = ApplicationContextUtils.getBean(KafkaBeanNames.KAFKA_ADMINS, Map.class);
        if (beans.isEmpty()) {
            return null;
        }
        if (!beans.containsKey(id)) {
            return resolveDefault(beans);
        }
        return beans.get(id);
    }
    
    /**
     * Convert declared topics to {@link NewTopic} list.
     */
    private List<NewTopic> buildNewTopicsForKafka(MessagingProperties.Kafka kafka) {
        List<NewTopic> list = new ArrayList<>();
        for (Map.Entry<String, MessagingProperties.Kafka.Topic> e : kafka.getTopics().entrySet()) {
            String name = e.getKey();
            MessagingProperties.Kafka.Topic t = e.getValue();
            if (t == null || !t.isEnabled()) {
                continue;
            }
            list.add(buildNewTopic(name, t));
        }
        return list;
    }
    
    /**
     * Build a single {@link NewTopic} and attach per-topic configs using {@link TopicConfig} constants.
     */
    private NewTopic buildNewTopic(String name, MessagingProperties.Kafka.Topic t) {
        NewTopic nt;
        if (t.getPartitions() != null && t.getReplicationFactor() != null) {
            nt = new NewTopic(name, t.getPartitions(), t.getReplicationFactor());
        } else if (t.getPartitions() != null) {
            nt = new NewTopic(name, Optional.of(t.getPartitions()), Optional.empty());
        } else if (t.getReplicationFactor() != null) {
            nt = new NewTopic(name, Optional.empty(), Optional.of(t.getReplicationFactor()));
        } else {
            nt = new NewTopic(name, Optional.empty(), Optional.empty());
        }
        nt.configs(buildTopicConfigs(t));
        return nt;
    }
    
    /**
     * Build topic-level configs (retention, bytes, cleanupPolicy, compression, ...).
     */
    private Map<String, String> buildTopicConfigs(MessagingProperties.Kafka.Topic t) {
        Map<String, String> cfg = new LinkedHashMap<>();
        
        putDurationMs(cfg, TopicConfig.RETENTION_MS_CONFIG, t.getRetention());
        putDataSizeBytes(cfg, TopicConfig.RETENTION_BYTES_CONFIG, t.getRetentionSize(), false);
        putDataSizeBytes(cfg, TopicConfig.SEGMENT_BYTES_CONFIG, t.getSegmentSize(), true);
        putDataSizeBytes(cfg, TopicConfig.MAX_MESSAGE_BYTES_CONFIG, t.getMaxMessageSize(), true);
        putDurationMs(cfg, TopicConfig.DELETE_RETENTION_MS_CONFIG, t.getDeleteRetention());
        
        if (t.getMinInsyncReplicas() != null) {
            cfg.put(TopicConfig.MIN_IN_SYNC_REPLICAS_CONFIG, String.valueOf(t.getMinInsyncReplicas()));
        }
        
        if (t.getCleanupPolicy() != null) {
            switch (t.getCleanupPolicy()) {
                case DELETE -> cfg.put(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_DELETE);
                case COMPACT -> cfg.put(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_COMPACT);
                case COMPACT_DELETE -> cfg.put(TopicConfig.CLEANUP_POLICY_CONFIG,
                        TopicConfig.CLEANUP_POLICY_COMPACT + "," + TopicConfig.CLEANUP_POLICY_DELETE);
            }
        }
        
        if (StringUtils.hasText(t.getCompressionType())) {
            cfg.put(TopicConfig.COMPRESSION_TYPE_CONFIG, t.getCompressionType());
        }
        if (t.getExtraConfigs() != null && !t.getExtraConfigs().isEmpty()) {
            cfg.putAll(t.getExtraConfigs());
        }
        return cfg;
    }
    
    /**
     * Put Duration as millis string if present.
     */
    private void putDurationMs(Map<String, String> m, String key, Duration d) {
        if (d != null) {
            m.put(key, String.valueOf(d.toMillis()));
        }
    }
    
    /**
     * Put DataSize as bytes string if present.
     * When {@code clampToInt} is true, value is clamped to {@link Integer#MAX_VALUE}
     * to satisfy broker configs that expect int (e.g., segment.bytes, max.message.bytes).
     */
    private void putDataSizeBytes(Map<String, String> m, String key, DataSize size, boolean clampToInt) {
        if (size == null) {
            return;
        }
        long bytes = size.toBytes();
        if (clampToInt && bytes > Integer.MAX_VALUE) {
            bytes = Integer.MAX_VALUE;
        }
        m.put(key, String.valueOf(bytes));
    }
    
    /**
     * Builds Kafka producer configuration map.
     */
    private Map<String, Object> buildProducerConfig(MessagingProperties.Kafka props) {
        Map<String, Object> cfg = new HashMap<>();
        putCommonProducerProps(cfg, props);
        applySecurity(cfg, props);
        return cfg;
    }
    
    /**
     * Put common producer properties (serializer, retries, clientId).
     */
    private void putCommonProducerProps(Map<String, Object> cfg, MessagingProperties.Kafka props) {
        MessagingProperties.Kafka.Producer p = props.getProducer();
        
        // Endpoint & reliability
        cfg.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, props.getBootstrapServers());
        cfg.put(ProducerConfig.CLIENT_ID_CONFIG, p.getClientId());
        cfg.put(ProducerConfig.ACKS_CONFIG, p.getAcks());
        if (p.getRetries() != null) {
            cfg.put(ProducerConfig.RETRIES_CONFIG, p.getRetries());
        }
        
        // Use serializer CLASSES so the factory owns lifecycle
        cfg.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, p.getKeySerializer());
        cfg.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, p.getValueSerializer());
        
        // Emit type headers -> consumer can read them with JsonDeserializer.USE_TYPE_INFO_HEADERS=true
        if (p.getAddTypeInfoHeaders() != null) {
            cfg.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, p.getAddTypeInfoHeaders());
        }
        
        // Baseline protocol (SSL/SASL details are appended in applySecurity(...))
        cfg.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, props.getSecurityProtocol().name());
        
        // Request size
        putMaxRequestSizeIfConfigured(cfg, p);
        
        // Others
        putIfNotNull(cfg, ProducerConfig.LINGER_MS_CONFIG, p.getLingerMs());
        putIfNotNull(cfg, ProducerConfig.BATCH_SIZE_CONFIG, p.getBatchSize());
        putIfNotNull(cfg, ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, p.getDeliveryTimeoutMs());
        putIfHasText(cfg, ProducerConfig.COMPRESSION_TYPE_CONFIG, p.getCompressionType());
        putIfNotNull(cfg, ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, p.getEnableIdempotence());
        putIfHasText(cfg, ProducerConfig.TRANSACTIONAL_ID_CONFIG, p.getTransactionalId());
        putIfNotNull(cfg, ProducerConfig.TRANSACTION_TIMEOUT_CONFIG, p.getTransactionTimeoutMs());
    }
    
    /**
     * Builds Kafka consumer configuration map.
     */
    private Map<String, Object> buildConsumerConfig(MessagingProperties.Kafka props) {
        Map<String, Object> cfg = new HashMap<>();
        putCommonConsumerProps(cfg, props);
        applySecurity(cfg, props);
        return cfg;
    }
    
    /**
     * Build consumer config map specialized for String values.
     */
    private Map<String, Object> buildConsumerConfigForString(MessagingProperties.Kafka conn) {
        Map<String, Object> cfg = buildConsumerConfig(conn);
        cfg.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        cfg.remove(JsonDeserializer.TRUSTED_PACKAGES);
        cfg.remove(JsonDeserializer.USE_TYPE_INFO_HEADERS);
        cfg.remove(JsonDeserializer.VALUE_DEFAULT_TYPE);
        return cfg;
    }
    
    /**
     * Build consumer config map specialized for byte[] values.
     */
    private Map<String, Object> buildConsumerConfigForBytes(MessagingProperties.Kafka conn) {
        Map<String, Object> cfg = buildConsumerConfig(conn);
        cfg.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        cfg.remove(JsonDeserializer.TRUSTED_PACKAGES);
        cfg.remove(JsonDeserializer.USE_TYPE_INFO_HEADERS);
        cfg.remove(JsonDeserializer.VALUE_DEFAULT_TYPE);
        return cfg;
    }
    
    /**
     * Put common consumer properties (deserializers, group id, offset reset).
     */
    private void putCommonConsumerProps(Map<String, Object> cfg, MessagingProperties.Kafka props) {
        MessagingProperties.Kafka.Consumer c = props.getConsumer();
        
        cfg.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, props.getBootstrapServers());
        cfg.put(ConsumerConfig.GROUP_ID_CONFIG, c.getGroupId());
        
        // Use classes so Spring Kafka manages deserializer lifecycle
        cfg.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, c.getKeyDeserializer());
        cfg.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, c.getValueDeserializer());
        
        // JsonDeserializer extras (applies only if valueDeserializer is JsonDeserializer)
        cfg.put(JsonDeserializer.TRUSTED_PACKAGES, c.getTrustedPackages());
        if (c.getUseTypeInfoHeaders() != null) {
            cfg.put(JsonDeserializer.USE_TYPE_INFO_HEADERS, c.getUseTypeInfoHeaders());
        }
        String defaultType = sanitizeValueDefaultType(c.getValueDefaultType(), c.getTrustedPackages());
        if (defaultType != null) {
            cfg.put(JsonDeserializer.VALUE_DEFAULT_TYPE, defaultType);
        }
        
        // Security protocol literal for completeness (also set by applySecurity if needed)
        cfg.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, props.getSecurityProtocol().name());
        
        // Honor the selected auto offset reset policy (e.g. earliest/latest)
        cfg.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, c.getAutoOffsetReset().name().toLowerCase());
        
        // Apply size caps
        putIfDataSize(cfg, ConsumerConfig.MAX_PARTITION_FETCH_BYTES_CONFIG, c.getPartitionFetchMaxSize());
        putIfDataSize(cfg, ConsumerConfig.FETCH_MAX_BYTES_CONFIG, c.getFetchMaxSize());
        
        // Others
        putIfNotNull(cfg, ConsumerConfig.MAX_POLL_RECORDS_CONFIG, c.getMaxPollRecords());
        putIfNotNull(cfg, ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, c.getMaxPollIntervalMs());
        putIfNotNull(cfg, ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, c.getSessionTimeoutMs());
        putIfNotNull(cfg, ConsumerConfig.HEARTBEAT_INTERVAL_MS_CONFIG, c.getHeartbeatIntervalMs());
        if (c.getEnableAutoCommit() != null) {
            cfg.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, c.getEnableAutoCommit());
        }
        putIfNotNull(cfg, ConsumerConfig.AUTO_COMMIT_INTERVAL_MS_CONFIG, c.getAutoCommitIntervalMs());
        
        if (StringUtils.hasText(c.getIsolationLevel())) {
            cfg.put(ConsumerConfig.ISOLATION_LEVEL_CONFIG, c.getIsolationLevel());
        }
    }
    
    private String sanitizeValueDefaultType(String fqcn, String trustedPackages) {
        if (!StringUtils.hasText(fqcn)) {
            return null;
        }
        String normalized = fqcn.trim();
        if (!isValidFqcn(normalized)) {
            log.warn("Kafka: valueDefaultType '{}' is not a valid FQCN -> ignored", normalized);
            return null;
        }
        if (!isAllowedByTrustedPackages(normalized, trustedPackages)) {
            log.warn("Kafka: valueDefaultType '{}' not allowed by trustedPackages='{}' -> ignored",
                    normalized, trustedPackages);
            return null;
        }
        return normalized;
    }
    
    private boolean isValidFqcn(String fqcn) {
        // Linear scan: dot-separated identifiers, each [A-Za-z_$][A-Za-z0-9_$]* (no nested quantifier,
        // so no deep regex recursion on long input).
        boolean segmentStart = true;
        for (int i = 0; i < fqcn.length(); i++) {
            char c = fqcn.charAt(i);
            if (c == '.') {
                if (segmentStart) {
                    return false;
                }
                segmentStart = true;
            } else if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || c == '_' || c == '$') {
                segmentStart = false;
            } else if (segmentStart || c < '0' || c > '9') {
                return false;
            }
        }
        return !segmentStart;
    }
    
    private boolean isAllowedByTrustedPackages(String fqcn, String trustedPackages) {
        if (!StringUtils.hasText(trustedPackages)) {
            return false;
        }
        String tp = trustedPackages.trim();
        
        if ("*".equals(tp)) {
            return fqcn.startsWith("com.fis.");
        }
        
        int lastDot = fqcn.lastIndexOf('.');
        String pkg = lastDot > 0 ? fqcn.substring(0, lastDot) : "";
        
        String[] allowed = tp.split(",");
        for (String p : allowed) {
            if (StringUtils.hasText(p) && pkg.startsWith(p.trim())) {
                return true;
            }
        }
        return false;
    }
    
    private void putMaxRequestSizeIfConfigured(Map<String, Object> cfg, MessagingProperties.Kafka.Producer props) {
        DataSize ds = props.getRequestMaxSize();
        if (ds != null) {
            long bytes = Math.min(ds.toBytes(), Integer.MAX_VALUE);
            cfg.put(ProducerConfig.MAX_REQUEST_SIZE_CONFIG, (int) bytes);
        }
    }
    
    /**
     * Apply SSL/SASL based on selected security protocol.
     */
    private void applySecurity(Map<String, Object> cfg, MessagingProperties.Kafka props) {
        switch (props.getSecurityProtocol()) {
            case SSL -> applySsl(cfg, props.getSsl());
            case SASL_PLAINTEXT -> applySasl(cfg, props.getSasl());
            case SASL_SSL -> {
                applySsl(cfg, props.getSsl());
                applySasl(cfg, props.getSasl());
            }
            default -> {
                // No-op
            }
        }
    }
    
    /**
     * Apply SSL settings to Kafka client config.
     */
    private void applySsl(Map<String, Object> cfg, MessagingProperties.Kafka.Ssl ssl) {
        if (ssl == null) {
            return;
        }
        
        // ssl.protocol
        if (ssl.getProtocol() != null) {
            cfg.put(SslConfigs.SSL_PROTOCOL_CONFIG, ssl.getProtocol().wireName());
        }
        
        // ssl.enabled.protocols
        String enabled = joinTlsProtocols(ssl.getEnabledProtocols());
        if (StringUtils.hasText(enabled)) {
            cfg.put(SslConfigs.SSL_ENABLED_PROTOCOLS_CONFIG, enabled);
        }
        
        // truststore
        putIfHasText(cfg, SslConfigs.SSL_TRUSTSTORE_LOCATION_CONFIG, ssl.getTruststoreLocation());
        putIfHasText(cfg, SslConfigs.SSL_TRUSTSTORE_PASSWORD_CONFIG, ssl.getTruststorePassword());
        if (ssl.getTruststoreType() != null) {
            cfg.put(SslConfigs.SSL_TRUSTSTORE_TYPE_CONFIG, storeTypeName(ssl.getTruststoreType()));
        }
        
        // keystore
        putIfHasText(cfg, SslConfigs.SSL_KEYSTORE_LOCATION_CONFIG, ssl.getKeystoreLocation());
        putIfHasText(cfg, SslConfigs.SSL_KEYSTORE_PASSWORD_CONFIG, ssl.getKeystorePassword());
        putIfHasText(cfg, SslConfigs.SSL_KEY_PASSWORD_CONFIG, ssl.getKeyPassword());
        if (ssl.getKeystoreType() != null) {
            cfg.put(SslConfigs.SSL_KEYSTORE_TYPE_CONFIG, storeTypeName(ssl.getKeystoreType()));
        }
        
        // Endpoint identification (hostname verification)
        cfg.put(SslConfigs.SSL_ENDPOINT_IDENTIFICATION_ALGORITHM_CONFIG,
                ssl.getEndpointIdentificationAlgorithm() == null ? "" : ssl.getEndpointIdentificationAlgorithm());
    }
    
    /**
     * Apply SASL settings to Kafka client config.
     */
    private void applySasl(Map<String, Object> cfg, MessagingProperties.Kafka.Sasl sasl) {
        if (sasl == null || sasl.getMechanism() == null) {
            return;
        }
        
        cfg.put(SaslConfigs.SASL_MECHANISM, sasl.getMechanism().name());
        putIfHasText(cfg, SaslConfigs.SASL_CLIENT_CALLBACK_HANDLER_CLASS, sasl.getClientCallbackHandlerClass());
        putIfHasText(cfg, SaslConfigs.SASL_KERBEROS_SERVICE_NAME, sasl.getKerberosServiceName());
        
        if (StringUtils.hasText(sasl.getJaasTemplate())) {
            cfg.put(SaslConfigs.SASL_JAAS_CONFIG, sasl.getJaasTemplate());
            return;
        }
        
        // Minimal JAAS for common mechanisms
        switch (sasl.getMechanism()) {
            case PLAIN, SCRAM_SHA_256, SCRAM_SHA_512 ->
                    cfg.put(SaslConfigs.SASL_JAAS_CONFIG, buildScramOrPlainJaas(sasl));
            case OAUTHBEARER -> applySaslOauthBearer(cfg, sasl);
            case GSSAPI -> applySaslGssapi(cfg, sasl);
            default -> {
                // Unknown or unsupported mechanism
            }
        }
    }
    
    /**
     * Build minimal JAAS for PLAIN/SCRAM.
     */
    private String buildScramOrPlainJaas(MessagingProperties.Kafka.Sasl sasl) {
        final String klass = (sasl.getMechanism() == MessagingProperties.Kafka.Sasl.Mechanism.PLAIN)
                ? "org.apache.kafka.common.security.plain.PlainLoginModule"
                : "org.apache.kafka.common.security.scram.ScramLoginModule";
        return String.format("%s required username=\"%s\" password=\"%s\";",
                klass, nonNull(sasl.getUsername()), nonNull(sasl.getPassword()));
    }
    
    /**
     * Apply SASL OAUTHBEARER settings to the Kafka client config.
     */
    private void applySaslOauthBearer(Map<String, Object> cfg, MessagingProperties.Kafka.Sasl sasl) {
        // Ensure a login callback handler is present. Use Kafka's default handler when the user did not provide any
        if (!StringUtils.hasText(sasl.getClientCallbackHandlerClass())) {
            cfg.put(SaslConfigs.SASL_LOGIN_CALLBACK_HANDLER_CLASS,
                    "org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginCallbackHandler");
        }
        
        // Build a minimal JAAS config for OAuthBearerLoginModule
        StringBuilder jaas = new StringBuilder("org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule required");
        if (StringUtils.hasText(sasl.getClientId())) {
            jaas.append(" clientId=\"").append(sasl.getClientId()).append("\"");
        }
        if (StringUtils.hasText(sasl.getClientSecret())) {
            jaas.append(" clientSecret=\"").append(sasl.getClientSecret()).append("\"");
        }
        if (StringUtils.hasText(sasl.getScope())) {
            jaas.append(" scope=\"").append(sasl.getScope()).append("\"");
        }
        jaas.append(" ;");
        cfg.put(SaslConfigs.SASL_JAAS_CONFIG, jaas.toString());
        
        // Mandatory token endpoint URL for OAuth token acquisition
        putIfHasText(cfg,
                SaslConfigs.SASL_OAUTHBEARER_TOKEN_ENDPOINT_URL,
                sasl.getTokenEndpointUrl());
        
        // Optional claim names used by validators/IdP-specific mappings
        putIfHasText(cfg,
                SaslConfigs.SASL_OAUTHBEARER_SUB_CLAIM_NAME,
                sasl.getSubClaimName());
        putIfHasText(cfg,
                SaslConfigs.SASL_OAUTHBEARER_SCOPE_CLAIM_NAME,
                sasl.getScopeClaimName());
    }
    
    /**
     * Apply SASL GSSAPI (Kerberos) settings to the Kafka client config.
     *
     * <p>If the user has not provided a custom JAAS template, this method generates a
     * minimal {@code Krb5LoginModule} stanza based on keytab/ticket-cache options.</p>
     */
    private void applySaslGssapi(Map<String, Object> cfg, MessagingProperties.Kafka.Sasl sasl) {
        // At this point we know no custom JAAS template was provided (checked by caller).
        StringBuilder jaas = new StringBuilder("com.sun.security.auth.module.Krb5LoginModule required");
        
        // Keytab-based login (recommended for services)
        if (Boolean.TRUE.equals(sasl.getUseKeyTab())) {
            jaas.append(" useKeyTab=true");
            if (StringUtils.hasText(sasl.getKeyTab())) {
                jaas.append(" keyTab=\"").append(sasl.getKeyTab()).append("\"");
            }
        }
        
        // Persist the key in the subject's private credentials
        if (Boolean.TRUE.equals(sasl.getStoreKey())) {
            jaas.append(" storeKey=true");
        }
        
        // Service principal, e.g., svc_fis@EXAMPLE.COM
        if (StringUtils.hasText(sasl.getPrincipal())) {
            jaas.append(" principal=\"").append(sasl.getPrincipal()).append("\"");
        }
        
        // Ticket cache-based login (workstation-style)
        if (Boolean.TRUE.equals(sasl.getUseTicketCache())) {
            jaas.append(" useTicketCache=true");
            if (StringUtils.hasText(sasl.getTicketCache())) {
                jaas.append(" ticketCache=\"").append(sasl.getTicketCache()).append("\"");
            }
        }
        jaas.append(" ;");
        cfg.put(SaslConfigs.SASL_JAAS_CONFIG, jaas.toString());
    }
    
    /**
     * Apply per-connection listener options onto a {@link ConcurrentKafkaListenerContainerFactory}.
     */
    private void applyListenerOptions(ConcurrentKafkaListenerContainerFactory<?, ?> lcf,
                                      MessagingProperties.Kafka props) {
        if (props == null) {
            return;
        }
        MessagingProperties.Kafka.Listener ls = props.getListener();
        if (ls == null) {
            return;
        }
        
        // Concurrency
        Integer concurrency = ls.getConcurrency();
        if (concurrency != null && concurrency > 0) {
            lcf.setConcurrency(concurrency);
        }
        
        // Ack mode
        if (ls.getAckMode() != null) {
            lcf.getContainerProperties().setAckMode(ls.getAckMode());
        }

        if (ls.getAutoStartup() != null) {
            lcf.setAutoStartup(ls.getAutoStartup());
        }
    }
    
    /**
     * Join TLS protocols list into Kafka wire format, e.g. "TLSv1.2,TLSv1.3".
     */
    private String joinTlsProtocols(List<MessagingProperties.Kafka.TlsProtocol> protocols) {
        if (CollectionUtils.isEmpty(protocols)) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (MessagingProperties.Kafka.TlsProtocol p : protocols) {
            if (p != null) {
                if (!sb.isEmpty()) {
                    sb.append(',');
                }
                sb.append(p.wireName());
            }
        }
        return sb.toString();
    }
    
    /**
     * Convert StoreType enum to Kafka expected literal (same as enum name).
     */
    private String storeTypeName(MessagingProperties.Kafka.StoreType type) {
        return type == null ? null : type.name();
    }
    
    /**
     * Put only when value has text.
     */
    private void putIfHasText(Map<String, Object> cfg, String key, String value) {
        if (StringUtils.hasText(value)) {
            cfg.put(key, value);
        }
    }
    
    private void putIfNotNull(Map<String, Object> cfg, String key, Object value) {
        if (value != null) {
            cfg.put(key, value);
        }
    }
    
    private void putIfDataSize(Map<String, Object> cfg, String key, DataSize size) {
        if (size == null) {
            return;
        }
        long bytes = Math.min(size.toBytes(), Integer.MAX_VALUE);
        cfg.put(key, (int) bytes);
    }
    
    /**
     * Null-safe string for JAAS formatting.
     */
    private String nonNull(String v) {
        return v == null ? "" : v;
    }
    
    /**
     * Resolve the default bean id from a given map of candidates.
     */
    private <T> T resolveDefault(Map<String, T> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        
        String id = properties.getKafkaDefault();
        if (!StringUtils.hasText(id) || !candidates.containsKey(id)) {
            id = candidates.keySet().iterator().next();
        }
        return candidates.get(id);
    }
    
    /**
     * If producer is configured to use the app ObjectMapper and value serializer is JsonSerializer,
     * hook a supplier that builds the serializer with that mapper.
     */
    private void maybeUseAppObjectMapperForProducer(
            DefaultKafkaProducerFactory<String, Object> pf,
            MessagingProperties.Kafka.Producer p) {
        if (!Boolean.TRUE.equals(p.getUseObjectMapper())) {
            return;
        }
        ObjectMapper mapper = objectMapperProvider.getIfAvailable();
        if (mapper == null || !isJsonSerializer(p.getValueSerializer())) {
            return;
        }
        
        pf.setValueSerializerSupplier(() -> {
            JsonSerializer<Object> s = new JsonSerializer<>(mapper);
            // Keep parity with config flag
            Boolean addHeaders = p.getAddTypeInfoHeaders();
            if (addHeaders != null) {
                s.setAddTypeInfo(addHeaders);
            }
            return s;
        });
    }
    
    /**
     * If consumer is configured to use the app ObjectMapper and value deserializer is JsonDeserializer,
     * override the value deserializer with one built from that mapper.
     */
    private void maybeUseAppObjectMapperForConsumer(
            DefaultKafkaConsumerFactory<String, Object> cf,
            MessagingProperties.Kafka props) {
        MessagingProperties.Kafka.Consumer c = props.getConsumer();
        if (c == null || !Boolean.TRUE.equals(c.getUseObjectMapper())) {
            return;
        }
        ObjectMapper mapper = objectMapperProvider.getIfAvailable();
        if (mapper == null || !isJsonDeserializer(c.getValueDeserializer())) {
            return;
        }
        
        // Build a JsonDeserializer using app's ObjectMapper
        JsonDeserializer<Object> value = new JsonDeserializer<>(mapper);
        
        // Mirror main flags
        if (StringUtils.hasText(c.getTrustedPackages())) {
            if ("*".equals(c.getTrustedPackages())) {
                value.addTrustedPackages("*");
            } else {
                value.addTrustedPackages(c.getTrustedPackages().split("\\s*,\\s*"));
            }
        }
        if (c.getUseTypeInfoHeaders() != null) {
            value.setUseTypeHeaders(c.getUseTypeInfoHeaders());
        }
        
        // Ensure the factory actually uses our instance
        cf.setValueDeserializer(value);
    }
    
    /**
     * Remove JsonSerializer property keys from config when we supply a serializer instance.
     */
    private void stripJsonSerializerConfigForSupplier(Map<String, Object> cfg) {
        cfg.remove(JsonSerializer.ADD_TYPE_INFO_HEADERS);
    }
    
    /**
     * Remove all spring.json.* entries to avoid double-configuration when supplying a deserializer instance.
     */
    private void stripJsonDeserializerConfigForInstance(Map<String, Object> cfg) {
        cfg.remove(JsonDeserializer.TRUSTED_PACKAGES);
        cfg.remove(JsonDeserializer.USE_TYPE_INFO_HEADERS);
        cfg.remove(JsonDeserializer.VALUE_DEFAULT_TYPE);
        cfg.remove(JsonDeserializer.KEY_DEFAULT_TYPE);
        cfg.remove(JsonDeserializer.TYPE_MAPPINGS);
        cfg.remove(JsonDeserializer.REMOVE_TYPE_INFO_HEADERS);
    }
    
    private boolean isJsonSerializer(String fqcn) {
        return JsonSerializer.class.getName().equals(fqcn);
    }
    
    private boolean isJsonDeserializer(String fqcn) {
        return JsonDeserializer.class.getName().equals(fqcn);
    }
    
    // endregion
}
