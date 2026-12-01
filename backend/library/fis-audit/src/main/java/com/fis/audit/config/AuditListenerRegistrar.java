package com.fis.audit.config;

import com.fis.audit.listener.EntityAuditListener;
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
 * Đăng ký {@link EntityAuditListener} vào Hibernate {@link EventListenerRegistry}
 * cho các sự kiện POST_INSERT / POST_UPDATE / POST_DELETE.
 *
 * @since 30/06/2026
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "audit", name = "enabled", havingValue = "true")
public class AuditListenerRegistrar {

    private final EntityManagerFactory entityManagerFactory;
    private final EntityAuditListener listener;

    @PostConstruct
    public void register() {
        SessionFactoryImplementor sessionFactory = entityManagerFactory.unwrap(SessionFactoryImplementor.class);
        EventListenerRegistry registry = sessionFactory.getServiceRegistry().getService(EventListenerRegistry.class);
        if (registry == null) {
            log.warn("EventListenerRegistry not available; entity audit listener NOT registered");
            return;
        }
        registry.appendListeners(EventType.POST_INSERT, listener);
        registry.appendListeners(EventType.POST_UPDATE, listener);
        registry.appendListeners(EventType.POST_DELETE, listener);
        log.info("EntityAuditListener registered for POST_INSERT/UPDATE/DELETE");
    }
}
