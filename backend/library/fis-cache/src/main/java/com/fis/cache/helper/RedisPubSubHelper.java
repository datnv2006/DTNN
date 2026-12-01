package com.fis.cache.helper;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.lang.NonNull;

import java.util.Arrays;
import java.util.Objects;

/**
 * @author Phuc Vu Minh
 * @since 25/08/2025
 */
@Slf4j
public record RedisPubSubHelper(RedisMessageListenerContainer container) {
    
    /**
     * Subscribe a listener to channel topics.
     *
     * @param listener MessageListener implementation
     * @param topics   channel names
     */
    public void subscribe(@NonNull MessageListener listener, @NonNull String... topics) {
        Arrays.stream(topics)
                .filter(Objects::nonNull)
                .forEach(t -> {
                    container.addMessageListener(listener, new ChannelTopic(t));
                    log.debug("Subscribed listener {} to topic '{}'", listener, t);
                });
        startIfNecessary();
    }
    
    /**
     * Subscribe a listener to pattern topics (e.g. 'orders.*').
     *
     * @param listener MessageListener implementation
     * @param patterns pattern strings
     */
    public void subscribePattern(@NonNull MessageListener listener, @NonNull String... patterns) {
        Arrays.stream(patterns)
                .filter(Objects::nonNull)
                .forEach(p -> {
                    container.addMessageListener(listener, new PatternTopic(p));
                    log.debug("Subscribed listener {} to pattern '{}'", listener, p);
                });
        startIfNecessary();
    }
    
    /**
     * Unsubscribe listener from given channel topics.
     * If no topics provided, removes all registrations of the listener.
     */
    public void unsubscribe(@NonNull MessageListener listener, String... topics) {
        if (topics == null || topics.length == 0) {
            container.removeMessageListener(listener);
            log.debug("Unsubscribed listener {} from all topics/patterns", listener);
            return;
        }
        
        Arrays.stream(topics)
                .filter(Objects::nonNull)
                .forEach(t -> {
                    container.removeMessageListener(listener, new ChannelTopic(t));
                    log.debug("Unsubscribed listener {} from topic '{}'", listener, t);
                });
    }
    
    /**
     * Unsubscribe listener from given patterns.
     */
    public void unsubscribePattern(@NonNull MessageListener listener, String... patterns) {
        Arrays.stream(patterns)
                .filter(Objects::nonNull)
                .forEach(p -> {
                    container.removeMessageListener(listener, new PatternTopic(p));
                    log.debug("Unsubscribed listener {} from pattern '{}'", listener, p);
                });
    }
    
    /**
     * @return whether the container is running.
     */
    public boolean isRunning() {
        return container.isRunning();
    }
    
    /**
     * Start the container (no-op if already running).
     */
    public void start() {
        if (!container.isRunning()) {
            container.start();
            log.info("RedisMessageListenerContainer started");
        }
    }
    
    /**
     * Stop the container (no-op if already stopped).
     */
    public void stop() {
        if (container.isRunning()) {
            container.stop();
            log.info("RedisMessageListenerContainer stopped");
        }
    }
    
    private void startIfNecessary() {
        if (container.isAutoStartup() && !isRunning()) {
            container.start();
        }
    }
}
