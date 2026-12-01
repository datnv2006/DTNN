package com.fis.messaging.core.impl;

import com.fis.messaging.config.properties.MessagingProperties;
import com.fis.messaging.constants.KafkaBeanNames;
import com.fis.messaging.core.KafkaAdminService;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.config.TopicConfig;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

/**
 * Default implementation of {@link KafkaAdminService} using Kafka {@link AdminClient}.
 *
 * @author Phuc Vu Minh
 * @since 21/09/2025
 */
@Service
@RequiredArgsConstructor
public class KafkaAdminServiceImpl implements KafkaAdminService {
    
    private final MessagingProperties messagingProperties;
    
    /**
     * AdminClient beans per logical connection id.
     */
    @Qualifier(KafkaBeanNames.KAFKA_ADMIN_CLIENTS)
    private final Map<String, AdminClient> kafkaAdmins;
    
    // region AdminClient Access
    
    @Override
    public AdminClient getAdminClient(String connectionId) {
        // If provided, try exact id
        if (StringUtils.hasText(connectionId)) {
            AdminClient admin = kafkaAdmins.get(connectionId);
            if (admin != null) {
                return admin;
            }
        }
        
        // Fallback to kafkaDefault from properties
        String def = messagingProperties.getKafkaDefault();
        if (StringUtils.hasText(def)) {
            AdminClient admin = kafkaAdmins.get(def);
            if (admin != null) {
                return admin;
            }
        }
        
        // Final fallback: first available
        if (!kafkaAdmins.isEmpty()) {
            return kafkaAdmins.values().iterator().next();
        }
        throw new IllegalStateException("No Kafka AdminClient beans are available.");
    }
    
    // endregion
    
    // region Create Topic
    
    @Override
    public void createTopic(String connectionId,
                            String topic,
                            Integer partitions,
                            Short replicationFactor,
                            Map<String, String> configs,
                            int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        AdminClient admin = getAdminClient(connectionId);
        
        NewTopic nt = buildNewTopic(topic, partitions, replicationFactor, configs);
        
        CreateTopicsResult res = admin.createTopics(Collections.singleton(nt));
        try {
            res.all().get(timeoutSec, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            // Idempotent: ignore if already exists
            if (ex.getCause() instanceof TopicExistsException) {
                return;
            }
            throw ex;
        }
    }
    
    @Override
    public void createTopics(String connectionId, List<String> topics, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopics(connectionId, topics, name -> new NewTopic(name, Optional.empty(), Optional.empty()),
                timeoutSec);
    }
    
    @Override
    public void createTopics(String connectionId,
                             List<String> topics,
                             Integer partitions,
                             Short replicationFactor,
                             Map<String, String> configs,
                             int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        createTopics(connectionId, topics,
                name -> buildNewTopic(name, partitions, replicationFactor, configs),
                timeoutSec);
    }
    
    // endregion
    
    // region List / Describe
    
    @Override
    public Set<String> listTopics(String connectionId, int timeoutSec) throws ExecutionException, InterruptedException, TimeoutException {
        AdminClient admin = getAdminClient(connectionId);
        return admin.listTopics().names().get(timeoutSec, TimeUnit.SECONDS);
    }
    
    @Override
    public TopicDescription describeTopic(String connectionId, String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        AdminClient admin = getAdminClient(connectionId);
        Map<String, TopicDescription> map =
                admin.describeTopics(Collections.singletonList(topic)).allTopicNames().get(timeoutSec, TimeUnit.SECONDS);
        return map.get(topic);
    }
    
    @Override
    public Map<String, String> describeTopicConfigs(String connectionId, String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        AdminClient admin = getAdminClient(connectionId);
        ConfigResource cr = new ConfigResource(ConfigResource.Type.TOPIC, topic);
        Map<ConfigResource, Config> res =
                admin.describeConfigs(Collections.singleton(cr)).all().get(timeoutSec, TimeUnit.SECONDS);
        Config cfg = res.get(cr);
        Map<String, String> out = new LinkedHashMap<>();
        for (ConfigEntry ce : cfg.entries()) {
            out.put(ce.name(), ce.value());
        }
        return out;
    }
    
    // endregion
    
    // region Alter Configs
    
    @Override
    public void alterTopicConfigs(String connectionId, String topic, Map<String, String> configs, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        if (CollectionUtils.isEmpty(configs)) {
            return; // No-op
        }
        AdminClient admin = getAdminClient(connectionId);
        ConfigResource cr = new ConfigResource(ConfigResource.Type.TOPIC, topic);
        List<AlterConfigOp> ops = new ArrayList<>();
        for (Map.Entry<String, String> e : configs.entrySet()) {
            ops.add(new AlterConfigOp(new ConfigEntry(e.getKey(), e.getValue()), AlterConfigOp.OpType.SET));
        }
        admin.incrementalAlterConfigs(Collections.singletonMap(cr, ops)).all().get(timeoutSec, TimeUnit.SECONDS);
    }
    
    @Override
    public void setRetention(String connectionId, String topic, Duration retention, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        if (retention == null) {
            return;
        }
        Map<String, String> m = Map.of(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(retention.toMillis()));
        alterTopicConfigs(connectionId, topic, m, timeoutSec);
    }
    
    @Override
    public void setRetentionSize(String connectionId, String topic, DataSize size, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        if (size == null) {
            return;
        }
        Map<String, String> m = Map.of(TopicConfig.RETENTION_BYTES_CONFIG, String.valueOf(size.toBytes()));
        alterTopicConfigs(connectionId, topic, m, timeoutSec);
    }
    
    @Override
    public void setSegmentSize(String connectionId, String topic, DataSize size, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        if (size == null) {
            return;
        }
        long bytes = size.toBytes();
        if (bytes > Integer.MAX_VALUE) {
            bytes = Integer.MAX_VALUE; // Broker expects int
        }
        Map<String, String> m = Map.of(TopicConfig.SEGMENT_BYTES_CONFIG, String.valueOf(bytes));
        alterTopicConfigs(connectionId, topic, m, timeoutSec);
    }
    
    @Override
    public void setMaxMessageSize(String connectionId, String topic, DataSize size, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        if (size == null) {
            return;
        }
        long bytes = size.toBytes();
        if (bytes > Integer.MAX_VALUE) {
            bytes = Integer.MAX_VALUE; // Broker expects int
        }
        Map<String, String> m = Map.of(TopicConfig.MAX_MESSAGE_BYTES_CONFIG, String.valueOf(bytes));
        alterTopicConfigs(connectionId, topic, m, timeoutSec);
    }
    
    @Override
    public void setCleanupPolicy(String connectionId, String topic, boolean compact, boolean delete, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        String value = resolveCleanupPolicy(compact, delete);
        Map<String, String> m = Map.of(TopicConfig.CLEANUP_POLICY_CONFIG, value);
        alterTopicConfigs(connectionId, topic, m, timeoutSec);
    }
    
    // endregion
    
    // region Partitions / Delete / Purge
    
    @Override
    public void increasePartitions(String connectionId, String topic, int newCount, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        AdminClient admin = getAdminClient(connectionId);
        Map<String, NewPartitions> req = Collections.singletonMap(topic, NewPartitions.increaseTo(newCount));
        admin.createPartitions(req).all().get(timeoutSec, TimeUnit.SECONDS);
    }
    
    @Override
    public void deleteTopic(String connectionId, String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        AdminClient admin = getAdminClient(connectionId);
        DeleteTopicsResult result = admin.deleteTopics(Collections.singletonList(topic));
        try {
            result.topicNameValues().get(topic).get(timeoutSec, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof UnknownTopicOrPartitionException) {
                return; // Idempotent: already removed
            }
            throw ex;
        }
    }
    
    @Override
    public void purgeTopic(String connectionId, String topic, int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        AdminClient admin = getAdminClient(connectionId);
        
        // Describe -> partitions
        TopicDescription desc = describeTopic(connectionId, topic, timeoutSec);
        
        // Fetch end offsets for all partitions
        Map<TopicPartition, OffsetSpec> latestReq = new HashMap<>();
        for (org.apache.kafka.common.TopicPartitionInfo pInfo : desc.partitions()) {
            latestReq.put(new TopicPartition(topic, pInfo.partition()), OffsetSpec.latest());
        }
        Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> endOffsets =
                admin.listOffsets(latestReq).all().get(timeoutSec, TimeUnit.SECONDS);
        
        // Delete records before end offset (purge)
        Map<TopicPartition, RecordsToDelete> deletes = new HashMap<>();
        for (Map.Entry<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> e : endOffsets.entrySet()) {
            deletes.put(e.getKey(), RecordsToDelete.beforeOffset(e.getValue().offset()));
        }
        admin.deleteRecords(deletes).all().get(timeoutSec, TimeUnit.SECONDS);
    }
    
    // endregion
    
    // region Internals
    
    /**
     * Internal reusable method for topic creation.
     *
     * @param connectionId Kafka connection ID
     * @param topics       list of topic names
     * @param builder      function to build NewTopic object
     * @param timeoutSec   timeout in seconds for creation
     */
    private void createTopics(String connectionId,
                              List<String> topics,
                              Function<String, NewTopic> builder,
                              int timeoutSec)
            throws ExecutionException, InterruptedException, TimeoutException {
        if (topics == null || topics.isEmpty()) {
            return;
        }
        
        AdminClient admin = getAdminClient(connectionId);
        
        List<String> names = topics.stream()
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        
        if (names.isEmpty()) {
            return;
        }
        
        List<NewTopic> nts = new ArrayList<>(names.size());
        for (String name : names) {
            nts.add(builder.apply(name));
        }
        
        CreateTopicsResult res = admin.createTopics(nts);
        
        for (String name : names) {
            try {
                res.values().get(name).get(timeoutSec, TimeUnit.SECONDS);
            } catch (ExecutionException ex) {
                if (ex.getCause() instanceof TopicExistsException) {
                    continue; // Already exists -> OK
                }
                throw ex;
            }
        }
    }
    
    private NewTopic buildNewTopic(String topic,
                                   Integer partitions,
                                   Short replicationFactor,
                                   Map<String, String> configs) {
        NewTopic nt;
        if (partitions != null && replicationFactor != null) {
            nt = new NewTopic(topic, partitions, replicationFactor);
        } else if (partitions != null) {
            nt = new NewTopic(topic, Optional.of(partitions), Optional.empty());
        } else if (replicationFactor != null) {
            nt = new NewTopic(topic, Optional.empty(), Optional.of(replicationFactor));
        } else {
            nt = new NewTopic(topic, Optional.empty(), Optional.empty()); // Broker defaults
        }
        
        if (!CollectionUtils.isEmpty(configs)) {
            nt.configs(configs);
        }
        
        return nt;
    }
    
    private String resolveCleanupPolicy(boolean compact, boolean delete) {
        if (compact && delete) {
            return TopicConfig.CLEANUP_POLICY_COMPACT + "," + TopicConfig.CLEANUP_POLICY_DELETE;
        }
        if (compact) {
            return TopicConfig.CLEANUP_POLICY_COMPACT;
        }
        return TopicConfig.CLEANUP_POLICY_DELETE;
    }
    
    // endregion
}
