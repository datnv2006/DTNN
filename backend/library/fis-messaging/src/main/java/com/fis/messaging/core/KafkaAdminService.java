package com.fis.messaging.core;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.TopicDescription;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * Runtime topic management service using Kafka AdminClient.
 * Provides describe, config alter, partitions increase, delete, and purge operations.
 *
 * @author Phuc Vu Minh
 * @since 21/09/2025
 */
public interface KafkaAdminService {
    
    /**
     * Default admin timeout in seconds used by no-timeout overloads.
     */
    int DEFAULT_TIMEOUT_SEC = 30;
    
    // region AdminClient Access
    
    /**
     * Resolve the {@link AdminClient} for a connection.
     *
     * <p>Resolution order:
     * <ol>
     *   <li>If {@code connectionId} is non-empty and known, return its client.</li>
     *   <li>Else use {@code messaging.kafkaDefault} if present and known.</li>
     *   <li>Else return the first available client.</li>
     * </ol>
     *
     * @param connectionId logical connection ID (nullable/blank to use default)
     * @return resolved {@link AdminClient}
     * @throws IllegalStateException if no AdminClient beans are available
     */
    AdminClient getAdminClient(String connectionId);
    
    // endregion
    
    // region Create Topic
    
    /**
     * Create a topic with optional partitions/replication/configs.
     * <p>Idempotent: MUST ignore {@code TopicExistsException}.</p>
     *
     * @param connectionId      logical connection ID (nullable/blank ⇒ default)
     * @param topic             topic name
     * @param partitions        number of partitions (nullable ⇒ broker default)
     * @param replicationFactor replication factor (nullable ⇒ broker default)
     * @param configs           optional topic configs (keys: {@code TopicConfig.*}) (nullable/empty ⇒ none)
     * @param timeoutSec        timeout in seconds
     * @throws ExecutionException   on non-ignorable broker error
     * @throws InterruptedException on interruption
     * @throws TimeoutException     on timeout
     */
    void createTopic(String connectionId,
                     String topic,
                     Integer partitions,
                     Short replicationFactor,
                     Map<String, String> configs,
                     int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: create topic (default connection & timeout), with explicit partitions/replication.
     */
    default void createTopic(String topic, int partitions, short replicationFactor)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopic(null, topic, partitions, replicationFactor, null, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: create topic (default connection & timeout) with configs; partitions/replication optional.
     */
    default void createTopic(String topic,
                             Integer partitions,
                             Short replicationFactor,
                             Map<String, String> configs)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopic(null, topic, partitions, replicationFactor, configs, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: create topic (explicit connection, default timeout).
     */
    default void createTopic(String connectionId,
                             String topic,
                             Integer partitions,
                             Short replicationFactor,
                             Map<String, String> configs)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopic(connectionId, topic, partitions, replicationFactor, configs, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: create a topic using broker defaults for partitions/replication,
     * default connection (messaging.kafkaDefault) and {@link #DEFAULT_TIMEOUT_SEC}.
     */
    default void createTopic(String topic)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopic(null, topic, null, null, null, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Create multiple topics using broker defaults for partitions/replication.
     * Idempotent per-topic: MUST ignore {@code TopicExistsException}.
     *
     * @param topics     list of topic names (null/empty => no-op)
     * @param timeoutSec timeout in seconds
     */
    void createTopics(String connectionId, List<String> topics, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: default connection & default timeout.
     */
    default void createTopics(List<String> topics)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopics(null, topics, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: default connection & custom timeout.
     */
    default void createTopics(List<String> topics, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopics(null, topics, timeoutSec);
    }
    
    /**
     * Convenience: explicit connection & default timeout.
     */
    default void createTopics(String connectionId, List<String> topics)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopics(connectionId, topics, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Create multiple topics with optional shared partitions/replication/configs.
     * Idempotent per-topic: MUST ignore {@code TopicExistsException}.
     *
     * @param topics            list of topic names (null/empty => no-op)
     * @param partitions        partitions for all topics (nullable => broker default)
     * @param replicationFactor replication factor for all topics (nullable => broker default)
     * @param configs           shared configs for all topics (nullable/empty => none)
     * @param timeoutSec        timeout in seconds
     */
    void createTopics(String connectionId,
                      List<String> topics,
                      Integer partitions,
                      Short replicationFactor,
                      Map<String, String> configs,
                      int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: default connection & timeout.
     */
    default void createTopics(List<String> topics,
                              Integer partitions,
                              Short replicationFactor,
                              Map<String, String> configs)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopics(null, topics, partitions, replicationFactor, configs, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: explicit connection & default timeout.
     */
    default void createTopics(String connectionId,
                              List<String> topics,
                              Integer partitions,
                              Short replicationFactor,
                              Map<String, String> configs)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopics(connectionId, topics, partitions, replicationFactor, configs, DEFAULT_TIMEOUT_SEC);
    }
    
    // endregion
    
    // region List / Describe
    
    /**
     * List all topic names in the selected Kafka connection.
     *
     * @param connectionId logical connection ID (nullable/blank to use default)
     * @param timeoutSec   timeout in seconds
     * @return a set of topic names
     * @throws ExecutionException   if the broker returns an error
     * @throws InterruptedException if the thread is interrupted
     * @throws TimeoutException     if the call exceeds the timeout
     */
    Set<String> listTopics(String connectionId, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: list topics using default connection and default timeout.
     */
    default Set<String> listTopics() throws ExecutionException, InterruptedException, TimeoutException {
        return listTopics(null, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: list topics using default connection and a custom timeout.
     */
    default Set<String> listTopics(int timeoutSec) throws ExecutionException, InterruptedException, TimeoutException {
        return listTopics(null, timeoutSec);
    }
    
    /**
     * Convenience: list topics for a specific connection with default timeout.
     */
    default Set<String> listTopics(String connectionId) throws ExecutionException, InterruptedException, TimeoutException {
        return listTopics(connectionId, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Describe a topic (partitions, replicas, ISR, leaders).
     *
     * @param connectionId logical connection ID (nullable/blank to use default)
     * @param topic        topic name
     * @param timeoutSec   timeout in seconds
     * @return {@link TopicDescription}
     * @throws ExecutionException   if the broker returns an error
     * @throws InterruptedException if the thread is interrupted
     * @throws TimeoutException     if the call exceeds the timeout
     */
    TopicDescription describeTopic(String connectionId, String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: describe using default connection & default timeout.
     */
    default TopicDescription describeTopic(String topic)
            throws ExecutionException, InterruptedException, TimeoutException {
        return describeTopic(null, topic, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: describe using default connection & custom timeout.
     */
    default TopicDescription describeTopic(String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        return describeTopic(null, topic, timeoutSec);
    }
    
    /**
     * Convenience: describe using explicit connection & default timeout.
     */
    default TopicDescription describeTopic(String connectionId, String topic)
            throws ExecutionException, InterruptedException, TimeoutException {
        return describeTopic(connectionId, topic, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Fetch the current topic configuration as a flat map.
     *
     * @param connectionId logical connection ID (nullable/blank to use default)
     * @param topic        topic name
     * @param timeoutSec   timeout in seconds
     * @return map of {@code configKey -> value}
     * @throws ExecutionException   if the broker returns an error
     * @throws InterruptedException if the thread is interrupted
     * @throws TimeoutException     if the call exceeds the timeout
     */
    Map<String, String> describeTopicConfigs(String connectionId, String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: configs with default connection & default timeout.
     */
    default Map<String, String> describeTopicConfigs(String topic)
            throws ExecutionException, InterruptedException, TimeoutException {
        return describeTopicConfigs(null, topic, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: configs with default connection & custom timeout.
     */
    default Map<String, String> describeTopicConfigs(String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        return describeTopicConfigs(null, topic, timeoutSec);
    }
    
    /**
     * Convenience: configs with explicit connection & default timeout.
     */
    default Map<String, String> describeTopicConfigs(String connectionId, String topic)
            throws ExecutionException, InterruptedException, TimeoutException {
        return describeTopicConfigs(connectionId, topic, DEFAULT_TIMEOUT_SEC);
    }
    
    // endregion
    
    // region Alter Configs
    
    /**
     * Incrementally set topic configs (mutable keys only). Keys not provided remain unchanged.
     * Implementations MUST use Incremental Alter Configs.
     *
     * @param connectionId logical connection ID (nullable/blank to use default)
     * @param topic        topic name
     * @param configs      configs to set; empty map is a no-op
     * @param timeoutSec   timeout in seconds
     * @throws ExecutionException   if the broker returns an error
     * @throws InterruptedException if the thread is interrupted
     * @throws TimeoutException     if the call exceeds the timeout
     */
    void alterTopicConfigs(String connectionId, String topic, Map<String, String> configs, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: alter configs on default connection & default timeout.
     */
    default void alterTopicConfigs(String topic, Map<String, String> configs)
            throws ExecutionException, InterruptedException, TimeoutException {
        alterTopicConfigs(null, topic, configs, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: alter configs on default connection & custom timeout.
     */
    default void alterTopicConfigs(String topic, Map<String, String> configs, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        alterTopicConfigs(null, topic, configs, timeoutSec);
    }
    
    /**
     * Convenience: alter configs on explicit connection & default timeout.
     */
    default void alterTopicConfigs(String connectionId, String topic, Map<String, String> configs)
            throws ExecutionException, InterruptedException, TimeoutException {
        alterTopicConfigs(connectionId, topic, configs, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: set {@code retention.ms} via {@link Duration}.
     */
    void setRetention(String connectionId, String topic, Duration retention, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience overloads for retention.
     */
    default void setRetention(String topic, Duration retention)
            throws ExecutionException, InterruptedException, TimeoutException {
        setRetention(null, topic, retention, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: set {@code retention.bytes} via {@link DataSize}.
     */
    void setRetentionSize(String connectionId, String topic, DataSize size, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience overloads for retention.bytes.
     */
    default void setRetentionSize(String topic, DataSize size)
            throws ExecutionException, InterruptedException, TimeoutException {
        setRetentionSize(null, topic, size, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: set {@code segment.bytes} via {@link DataSize}. Implementations SHOULD clamp to {@code Integer.MAX_VALUE}.
     */
    void setSegmentSize(String connectionId, String topic, DataSize size, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience overload for segment.bytes.
     */
    default void setSegmentSize(String topic, DataSize size)
            throws ExecutionException, InterruptedException, TimeoutException {
        setSegmentSize(null, topic, size, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: set {@code max.message.bytes} via {@link DataSize}. Implementations SHOULD clamp to {@code Integer.MAX_VALUE}.
     */
    void setMaxMessageSize(String connectionId, String topic, DataSize size, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience overload for max.message.bytes.
     */
    default void setMaxMessageSize(String topic, DataSize size)
            throws ExecutionException, InterruptedException, TimeoutException {
        setMaxMessageSize(null, topic, size, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Convenience: set {@code cleanup.policy} (delete / compact / both).
     */
    void setCleanupPolicy(String connectionId, String topic, boolean compact, boolean delete, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience overload for cleanup.policy.
     */
    default void setCleanupPolicy(String topic, boolean compact, boolean delete)
            throws ExecutionException, InterruptedException, TimeoutException {
        setCleanupPolicy(null, topic, compact, delete, DEFAULT_TIMEOUT_SEC);
    }
    
    // endregion
    
    // region Partitions / Delete / Purge
    
    /**
     * Increase the total number of partitions (Kafka only allows increasing).
     *
     * @param connectionId logical connection ID (nullable/blank to use default)
     * @param topic        topic name
     * @param newCount     new total partition count (&gt;= current + 1)
     * @param timeoutSec   timeout in seconds
     * @throws ExecutionException   if the broker returns an error
     * @throws InterruptedException if the thread is interrupted
     * @throws TimeoutException     if the call exceeds the timeout
     */
    void increasePartitions(String connectionId, String topic, int newCount, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: increase partitions on default connection & default timeout.
     */
    default void increasePartitions(String topic, int newCount)
            throws ExecutionException, InterruptedException, TimeoutException {
        increasePartitions(null, topic, newCount, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Delete a topic. MUST be idempotent: ignore {@code UnknownTopicOrPartition}.
     *
     * @param connectionId logical connection ID (nullable/blank to use default)
     * @param topic        topic name
     * @param timeoutSec   timeout in seconds
     * @throws ExecutionException   if the broker returns a non-ignorable error
     * @throws InterruptedException if the thread is interrupted
     * @throws TimeoutException     if the call exceeds the timeout
     */
    void deleteTopic(String connectionId, String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: delete on default connection & default timeout.
     */
    default void deleteTopic(String topic)
            throws ExecutionException, InterruptedException, TimeoutException {
        deleteTopic(null, topic, DEFAULT_TIMEOUT_SEC);
    }
    
    /**
     * Purge all records in a topic (delete before end offset for every partition).
     * MUST be idempotent: purging an empty topic is a no-op.
     *
     * @param connectionId logical connection ID (nullable/blank to use default)
     * @param topic        topic name
     * @param timeoutSec   timeout in seconds
     * @throws ExecutionException   if the broker returns an error
     * @throws InterruptedException if the thread is interrupted
     * @throws TimeoutException     if the call exceeds the timeout
     */
    void purgeTopic(String connectionId, String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException;
    
    /**
     * Convenience: purge on default connection & default timeout.
     */
    default void purgeTopic(String topic)
            throws ExecutionException, InterruptedException, TimeoutException {
        purgeTopic(null, topic, DEFAULT_TIMEOUT_SEC);
    }
    
    // endregion
}
