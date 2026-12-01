package com.fis.messaging.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.util.Assert;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 14/09/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "messaging")
public class MessagingProperties {
    
    /**
     * Default Kafka connection name. If blank or not found, the first defined entry is used.
     */
    private String kafkaDefault;
    
    /**
     * Default Rabbit connection name. If blank or not found, the first defined entry is used.
     */
    private String rabbitDefault;
    
    /**
     * When {@code true}, programmatically disables Spring Boot's Kafka auto-configuration
     */
    private boolean disableKafkaAutoConfig = true;
    
    /**
     * When {@code true}, programmatically disables Spring Boot's RabbitMQ auto-configuration
     */
    private boolean disableRabbitAutoConfig = false;
    
    /**
     * When true, enables listener infrastructure
     * Default: {@code true}.
     */
    private boolean kafkaListenerEnabled = true;
    
    /**
     * When true, enables listener infrastructure
     * Default: {@code true}.
     */
    private boolean rabbitListenerEnabled = true;
    
    /**
     * Map of named Kafka connections. The key is a logical connection name
     * (e.g., {@code main}, {@code audit}, {@code reporting}).
     */
    private Map<String, Kafka> kafka = new LinkedHashMap<>();
    
    /**
     * Map of named RabbitMQ connections. The key is a logical connection name
     * (e.g., {@code primary}, {@code billing}).
     */
    private Map<String, Rabbit> rabbit = new LinkedHashMap<>();
    
    /**
     * Kafka connection configuration.
     */
    @Data
    public static class Kafka {
        /**
         * Kafka bootstrap servers in the form {@code host1:9092,host2:9092}.
         * Default is {@code localhost:9092}.
         */
        private String bootstrapServers = "localhost:9092";
        
        /**
         * Toggle to enable Kafka AdminClient.
         * Default: false (disabled).
         */
        private boolean adminClientEnabled = false;
        
        /**
         * Security protocol for Kafka connections.
         * Default: {@link SecurityProtocol#PLAINTEXT}.
         */
        private SecurityProtocol securityProtocol = SecurityProtocol.PLAINTEXT;
        
        /**
         * SSL options used when {@link #securityProtocol} is {@link SecurityProtocol#SSL} or {@link SecurityProtocol#SASL_SSL}.
         */
        private Ssl ssl = new Ssl();
        
        /**
         * SASL options used when {@link #securityProtocol} is {@link SecurityProtocol#SASL_PLAINTEXT} or {@link SecurityProtocol#SASL_SSL}.
         */
        private Sasl sasl = new Sasl();
        
        /**
         * Producer-specific options.
         */
        private Producer producer = new Producer();
        
        /**
         * Consumer-specific options.
         */
        private Consumer consumer = new Consumer();
        
        /**
         * Listener-specific configuration.
         * Controls @KafkaListener container behavior.
         */
        private Listener listener = new Listener();
        
        /**
         * Whether to create declared topics on startup for this connection.
         * Default: {@code false}.
         */
        private boolean createTopicsOnStartup = false;
        
        /**
         * Declared topics for this connection. Key = topic name.
         */
        private Map<String, Topic> topics = new LinkedHashMap<>();
        
        /**
         * Topic definition for programmatic creation.
         */
        @Data
        public static class Topic {
            /**
             * Enable creating this topic on startup.
             * Default: {@code true}.
             */
            private boolean enabled = true;
            
            /**
             * Number of partitions. If null, broker default is used.
             */
            private Integer partitions;
            
            /**
             * Replication factor (1..N). If null, broker default is used.
             */
            private Short replicationFactor;
            
            /**
             * Log retention time (retention.ms).
             */
            private Duration retention;
            
            /**
             * Log retention size across all segments (retention.bytes).
             */
            private DataSize retentionSize;
            
            /**
             * Maximum size of a single log segment file (segment.bytes).
             * When a segment reaches this size, a new segment is rolled.
             */
            private DataSize segmentSize;
            
            /**
             * Maximum size of a single message (max.message.bytes).
             * Messages larger than this value will be rejected by the broker.
             */
            private DataSize maxMessageSize;
            
            /**
             * Minimum in-sync replicas (min.insync.replicas).
             */
            private Integer minInsyncReplicas;
            
            /**
             * Topic cleanup policy.
             */
            private CleanupPolicy cleanupPolicy;
            
            /**
             * Time to retain delete tombstone markers for compacted topics (delete.retention.ms).
             */
            private Duration deleteRetention;
            
            /**
             * Compression type (compression.type): gzip, lz4, zstd, snappy, producer.
             */
            private String compressionType;
            
            /**
             * Extra raw configs (advanced / broker-specific).
             */
            private Map<String, String> extraConfigs = new LinkedHashMap<>();
        }
        
        /**
         * Cleanup policy for topics.
         */
        public enum CleanupPolicy {
            DELETE, COMPACT, COMPACT_DELETE
        }
        
        @Data
        public static class Listener {
            /**
             * Container concurrency (number of threads).
             */
            private Integer concurrency;
            
            /**
             * Acknowledgment mode for Kafka listener.
             */
            private ContainerProperties.AckMode ackMode;

            /**
             * {@code false} = container được tạo nhưng KHÔNG tự chạy ⇒ không tham gia consumer group.
             * Dùng để máy dev chạy service local trỏ Kafka DEV không giành partition của bản deploy
             * (14/10/2026). {@code null} = mặc định Spring (tự chạy).
             */
            private Boolean autoStartup;
        }
        
        /**
         * Kafka Producer properties for a connection.
         */
        @Data
        public static class Producer {
            /**
             * Enable producer-side beans (ProducerFactory/KafkaTemplate) for this connection.
             * Default: {@code true}.
             */
            private boolean enabled = true;
            
            /**
             * Client identifier used by producers for metrics/logging.
             * Default: {@code fis-messaging}.
             */
            private String clientId = "fis-messaging";
            
            /**
             * Acknowledgement setting for Kafka Producer ({@code all}, {@code 1}, {@code 0}).
             * Default: {@code all}.
             */
            private String acks = "all";
            
            /**
             * Retry count for transient produce failures.
             * Default: {@code 3}.
             */
            private Integer retries = 3;
            
            /**
             * Key serializer FQCN.
             * Default: {@code org.apache.kafka.common.serialization.StringSerializer}.
             */
            private String keySerializer = "org.apache.kafka.common.serialization.StringSerializer";
            
            /**
             * Value serializer FQCN.
             * Default: {@code org.springframework.kafka.support.serializer.JsonSerializer}.
             */
            private String valueSerializer = "org.springframework.kafka.support.serializer.JsonSerializer";
            
            /**
             * When {@code true} and {@link #valueSerializer} is Spring Kafka {@code JsonSerializer},
             * the producer will use the application's {@link com.fasterxml.jackson.databind.ObjectMapper}
             * bean instead of the serializer's default mapper.
             * Default: {@code true}.
             */
            private Boolean useObjectMapper = Boolean.TRUE;
            
            /**
             * Whether JsonSerializer add type info headers.
             */
            private Boolean addTypeInfoHeaders = Boolean.TRUE;
            
            /**
             * Maximum request size (Kafka {@code max.request.size}).
             */
            private DataSize requestMaxSize;
            
            /**
             * Linger before sending batches (Kafka {@code linger.ms}).
             */
            private Integer lingerMs;
            
            /**
             * Batch size in bytes (Kafka {@code batch.size}).
             */
            private Integer batchSize;
            
            /**
             * Delivery timeout (Kafka {@code delivery.timeout.ms}).
             */
            private Integer deliveryTimeoutMs;
            
            /**
             * Compression algorithm (Kafka {@code compression.type}: {@code gzip}, {@code lz4}, {@code zstd}, {@code snappy}).
             */
            private String compressionType;
            
            /**
             * Enable idempotent producer (Kafka {@code enable.idempotence}).
             */
            private Boolean enableIdempotence;
            
            /**
             * Transactional id (enables transactions when set) (Kafka {@code transactional.id}).
             */
            private String transactionalId;
            
            /**
             * Transaction timeout in ms (Kafka {@code transaction.timeout.ms}).
             */
            private Integer transactionTimeoutMs;
        }
        
        /**
         * Kafka Consumer properties for a connection.
         */
        @Data
        public static class Consumer {
            /**
             * Enable consumer-side beans (ConsumerFactory/ListenerContainerFactory) for this connection.
             * Default: {@code true}.
             */
            private boolean enabled = true;
            
            /**
             * Default consumer group id.
             * Default: {@code fis-default}.
             */
            private String groupId = "fis-default";
            
            /**
             * Auto offset reset policy when no offset or offset is invalid.
             * Default: {@link AutoOffsetReset#EARLIEST}.
             */
            private AutoOffsetReset autoOffsetReset = AutoOffsetReset.EARLIEST;
            
            /**
             * Trusted packages for JsonDeserializer. Use "*" for convenience; restrict in production.
             * Default: {@code "*"}.
             */
            private String trustedPackages = "*";
            
            /**
             * Key deserializer FQCN.
             * Default: {@code org.apache.kafka.common.serialization.StringDeserializer}.
             */
            private String keyDeserializer = "org.apache.kafka.common.serialization.StringDeserializer";
            
            /**
             * Value deserializer FQCN.
             * Default: {@code org.springframework.kafka.support.serializer.JsonDeserializer}.
             */
            private String valueDeserializer = "org.springframework.kafka.support.serializer.JsonDeserializer";
            
            /**
             * When {@code true} and {@link #valueDeserializer} is Spring Kafka {@code JsonDeserializer},
             * the consumer will use the application's {@link com.fasterxml.jackson.databind.ObjectMapper}
             * bean instead of the deserializer's default mapper.
             * Default: {@code true}.
             */
            private Boolean useObjectMapper = Boolean.TRUE;
            
            /**
             * Whether JsonDeserializer uses type info headers.
             */
            private Boolean useTypeInfoHeaders = Boolean.TRUE;
            
            /**
             * Default target type FQCN for JsonDeserializer (optional).
             */
            private String valueDefaultType;
            
            /**
             * Max size per partition in a single fetch (Kafka {@code max.partition.fetch.bytes}).
             */
            private DataSize partitionFetchMaxSize;
            
            /**
             * Max size across all partitions in a single fetch (Kafka {@code fetch.max.bytes}).
             */
            private DataSize fetchMaxSize;
            
            /**
             * Max poll records per {@code poll()} (Kafka {@code max.poll.records}).
             */
            private Integer maxPollRecords;
            
            /**
             * Max poll interval in ms (Kafka {@code max.poll.interval.ms}).
             */
            private Integer maxPollIntervalMs;
            
            /**
             * Session timeout in ms (Kafka {@code session.timeout.ms}).
             */
            private Integer sessionTimeoutMs;
            
            /**
             * Heartbeat interval in ms (Kafka {@code heartbeat.interval.ms}).
             */
            private Integer heartbeatIntervalMs;
            
            /**
             * Enable auto commit (Kafka {@code enable.auto.commit}).
             * Default: {@code true}.
             */
            private Boolean enableAutoCommit = Boolean.TRUE;
            
            /**
             * Auto commit interval in ms (Kafka {@code auto.commit.interval.ms}).
             */
            private Integer autoCommitIntervalMs;
            
            /**
             * Isolation level (Kafka {@code isolation.level}): {@code read_uncommitted} or {@code read_committed}.
             */
            private String isolationLevel;
        }
        
        /**
         * SSL configuration for Kafka clients.
         * <p>Only applied when {@link #securityProtocol} is {@code SSL} or {@code SASL_SSL}.</p>
         */
        @Data
        public static class Ssl {
            /**
             * Single TLS protocol to use for {@code ssl.protocol}. Default: {@link TlsProtocol#TLSV1_2}.
             */
            private TlsProtocol protocol = TlsProtocol.TLSV1_2;
            
            /**
             * Enabled TLS protocol versions for {@code ssl.enabled.protocols}.
             * Default: {@code [TLSV1_2, TLSV1_3]}.
             */
            private List<TlsProtocol> enabledProtocols = List.of(TlsProtocol.TLSV1_2, TlsProtocol.TLSV1_3);
            
            /**
             * Truststore file path (e.g., {@code /etc/certs/kafka.truststore.jks}).
             */
            private String truststoreLocation;
            
            /**
             * Truststore password.
             */
            private String truststorePassword;
            
            /**
             * Truststore type. Default: {@link StoreType#JKS}.
             */
            private StoreType truststoreType = StoreType.JKS;
            
            /**
             * Keystore file path for mutual TLS (optional).
             */
            private String keystoreLocation;
            
            /**
             * Keystore password (optional).
             */
            private String keystorePassword;
            
            /**
             * Private key password (optional).
             */
            private String keyPassword;
            
            /**
             * Keystore type. Default: {@link StoreType#JKS}.
             */
            private StoreType keystoreType = StoreType.JKS;
            
            /**
             * Endpoint identification algorithm (hostname verification).
             * Use {@code https} to enable, or empty to disable. Default: {@code https}.
             */
            private String endpointIdentificationAlgorithm = "https";
        }
        
        /**
         * SASL configuration for Kafka clients.
         * <p>Only applied when {@link #securityProtocol} is {@code SASL_PLAINTEXT} or {@code SASL_SSL}.</p>
         */
        @Data
        public static class Sasl {
            /**
             * SASL mechanism. Common values: PLAIN, SCRAM_SHA_256, SCRAM_SHA_512, OAUTHBEARER, GSSAPI.
             * Default: {@link Mechanism#PLAIN}.
             */
            private Mechanism mechanism = Mechanism.PLAIN;
            
            /**
             * Username for PLAIN/SCRAM (ignored for OAUTHBEARER/GSSAPI unless JAAS template requires).
             */
            private String username;
            
            /**
             * Password for PLAIN/SCRAM.
             */
            private String password;
            
            /**
             * Optional custom JAAS config template. If set, overrides built-in template.
             * Example:
             * {@code org.apache.kafka.common.security.plain.PlainLoginModule required username="u" password="p"; }
             */
            private String jaasTemplate;
            
            /**
             * Kerberos service name for GSSAPI (optional).
             */
            private String kerberosServiceName;
            
            /**
             * SASL client callback handler class (optional), e.g., for OAUTHBEARER token retrieval.
             */
            private String clientCallbackHandlerClass;
            
            // ---- OAUTHBEARER ----
            /**
             * OAuth client_id for OAuthBearerLoginModule.
             */
            private String clientId;
            
            /**
             * OAuth client_secret for OAuthBearerLoginModule.
             */
            private String clientSecret;
            
            /**
             * Optional OAuth scope; depends on IdP config.
             */
            private String scope;
            
            /**
             * Token endpoint URL (OIDC/OAuth2) used by the login handler.
             */
            private String tokenEndpointUrl;
            
            /**
             * Optional: name of JWT 'sub' claim used by validator (default 'sub').
             */
            private String subClaimName;
            
            /**
             * Optional: name of JWT 'scope' claim used by validator (provider-specific).
             */
            private String scopeClaimName;
            
            // ---- GSSAPI (Kerberos) ----
            /**
             * Kerberos principal, e.g. 'svc_fis@EXAMPLE.COM'.
             */
            private String principal;
            
            /**
             * Path to keytab file when using keytab login.
             */
            private String keyTab;
            
            /**
             * Whether to use keytab for login. Default: true.
             */
            private Boolean useKeyTab = Boolean.TRUE;
            
            /**
             * Whether to store key. Default: true.
             */
            private Boolean storeKey = Boolean.TRUE;
            
            /**
             * Whether to use ticket cache instead of keytab. Default: false.
             */
            private Boolean useTicketCache = Boolean.FALSE;
            
            /**
             * Optional ticket cache path if useTicketCache=true.
             */
            private String ticketCache;
            
            /**
             * Supported SASL mechanisms.
             */
            public enum Mechanism {
                PLAIN, SCRAM_SHA_256, SCRAM_SHA_512, OAUTHBEARER, GSSAPI
            }
        }
        
        /**
         * Kafka security protocol options.
         */
        public enum SecurityProtocol {
            /**
             * No authentication nor encryption.
             */
            PLAINTEXT,
            
            /**
             * SASL authentication without TLS.
             */
            SASL_PLAINTEXT,
            
            /**
             * TLS encryption without SASL authentication.
             */
            SSL,
            
            /**
             * SASL authentication over TLS encryption.
             */
            SASL_SSL
        }
        
        /**
         * Consumer auto offset reset policies.
         */
        public enum AutoOffsetReset {
            /**
             * Automatically reset offset to the earliest available.
             */
            EARLIEST,
            
            /**
             * Automatically reset offset to the latest.
             */
            LATEST,
            
            /**
             * Do not reset; fail if no offset.
             */
            NONE
        }
        
        /**
         * Supported TLS protocol versions.
         */
        public enum TlsProtocol {
            TLSV1_2("TLSv1.2"),
            TLSV1_3("TLSv1.3");
            
            private final String wire;
            
            TlsProtocol(String wire) {
                this.wire = wire;
            }
            
            public String wireName() {
                return wire;
            }
        }
        
        /**
         * Supported keystore/truststore types.
         */
        public enum StoreType {
            /**
             * Java KeyStore.
             */
            JKS,
            
            /**
             * PKCS#12 store.
             */
            PKCS12,
            
            /**
             * PEM files (Kafka supports this via {@code ssl.*.type=PEM}).
             */
            PEM
        }
    }
    
    @Data
    public static class Rabbit {
        /**
         * RabbitMQ server host.
         * Default: {@code localhost}.
         */
        private String host = "localhost";
        
        /**
         * RabbitMQ server port.
         * Default: {@code 5672}.
         */
        private int port = 5672;
        
        /**
         * RabbitMQ username.
         * Default: {@code guest}.
         */
        private String username = "guest";
        
        /**
         * RabbitMQ password.
         * Default: {@code guest}.
         */
        private String password = "guest";
        
        /**
         * RabbitMQ virtual host.
         * Default: {@code /}.
         */
        private String virtualHost = "/";
        
        /**
         * Whether to enable publisher confirms (CORRELATED).
         * Default: {@code true}.
         */
        private boolean publisherConfirm = true;
        
        /**
         * Whether to enable publisher returns.
         * Default: {@code true}.
         */
        private boolean publisherReturns = true;
        
        /**
         * When true, declare resources (exchanges/queues/bindings) on startup.
         * Default: {@code false}.
         */
        private boolean createOnStartup = false;
        
        /**
         * Declared exchanges (key = exchange name).
         */
        private Map<String, Exchange> exchanges = new LinkedHashMap<>();
        
        /**
         * Declared queues (key = queue name).
         */
        private Map<String, Queue> queues = new LinkedHashMap<>();
        
        /**
         * Declared bindings (key = arbitrary id for readability).
         */
        private Map<String, Binding> bindings = new LinkedHashMap<>();
        
        /**
         * Supported exchange types.
         */
        public enum ExchangeType {DIRECT, TOPIC, FANOUT, HEADERS}
        
        @Data
        public static class Exchange {
            /**
             * Exchange type. Required.
             */
            private ExchangeType type;
            
            /**
             * Durable exchange. Default: {@code true}.
             */
            private boolean durable = true;
            
            /**
             * Auto-delete exchange. Default: {@code false}.
             */
            private boolean autoDelete = false;
            
            /**
             * Internal exchange (server-side only). Default: {@code false}.
             */
            private boolean internal = false;
            
            /**
             * Extra arguments (DLX, alternate-exchange, etc.).
             */
            private Map<String, Object> arguments = new LinkedHashMap<>();
            
            /**
             * Simple validator to keep config sane.
             */
            public void validate(String name) {
                Assert.notNull(type, () -> "Rabbit.exchange[" + name + "].type is required");
            }
        }
        
        @Data
        public static class Queue {
            /**
             * Durable queue. Default: {@code true}.
             */
            private boolean durable = true;
            
            /**
             * Exclusive queue. Default: {@code false}.
             */
            private boolean exclusive = false;
            
            /**
             * Auto-delete queue. Default: {@code false}.
             */
            private boolean autoDelete = false;
            
            /**
             * Extra arguments (x-message-ttl, x-dead-letter-exchange, etc.).
             */
            private Map<String, Object> arguments = new LinkedHashMap<>();
        }
        
        @Data
        public static class Binding {
            /**
             * Exchange name (required).
             */
            private String exchange;
            
            /**
             * Queue name (destination) (required).
             */
            private String queue;
            
            /**
             * Routing key (optional; ignored for HEADERS).
             */
            private String routingKey = "";
            
            /**
             * Extra bind arguments (for HEADERS or advanced use).
             */
            private Map<String, Object> arguments = new LinkedHashMap<>();
        }
    }
}
