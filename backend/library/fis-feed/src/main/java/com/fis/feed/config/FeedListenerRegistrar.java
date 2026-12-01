package com.fis.feed.config;

import com.fis.feed.listener.DataFeedListener;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManagerFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Đăng ký {@link DataFeedListener} vào Hibernate cho POST_INSERT/UPDATE/DELETE. Chỉ tồn tại khi
 * {@code feed.enabled=true}: cờ tắt thì không có listener nào gắn vào Hibernate.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "feed", name = "enabled", havingValue = "true")
public class FeedListenerRegistrar {

    private final EntityManagerFactory entityManagerFactory;
    private final DataFeedListener listener;

    @PostConstruct
    public void register() {
        SessionFactoryImplementor sessionFactory = entityManagerFactory.unwrap(SessionFactoryImplementor.class);
        EventListenerRegistry registry = sessionFactory.getServiceRegistry().getService(EventListenerRegistry.class);
        if (registry == null) {
            log.warn("EventListenerRegistry not available; DataFeedListener NOT registered");
            return;
        }
        registry.appendListeners(EventType.POST_INSERT, listener);
        registry.appendListeners(EventType.POST_UPDATE, listener);
        registry.appendListeners(EventType.POST_DELETE, listener);
        log.info("DataFeedListener registered for POST_INSERT/UPDATE/DELETE");
    }
}
