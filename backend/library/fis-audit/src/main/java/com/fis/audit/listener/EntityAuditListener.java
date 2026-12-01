package com.fis.audit.listener;

import com.fis.audit.config.AuditAsyncConfig;
import com.fis.audit.config.properties.AuditProperties;
import com.fis.audit.publisher.AuditEventPublisher;
import com.fis.audit.service.AuditToggleService;
import com.fis.common.model.audit.AuditEventMessage;
import com.fis.common.model.audit.AuditFieldChange;
import com.fis.security.util.SecurityUtils;
import jakarta.persistence.Table;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.metamodel.mapping.AttributeMapping;
import org.hibernate.metamodel.mapping.SelectableMapping;
import org.hibernate.persister.entity.AbstractEntityPersister;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.type.Type;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Hibernate event listener bắt INSERT/UPDATE/DELETE entity → dựng {@link AuditEventMessage} và
 * publish sang Kafka qua {@link AuditEventPublisher}. Việc ghi MongoDB do
 * {@link AuditEventKafkaListener} (chỉ bật ở log-service) đảm nhiệm.
 *
 * @since 30/06/2026
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "audit", name = "enabled", havingValue = "true")
public class EntityAuditListener
        implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {

    /** Bảng hạ tầng audit/log không tự ghi log về chính nó. */
    private static final Set<String> EXCLUDED = Set.of("AuditConfig");

    private final AuditToggleService toggle;
    private final AuditEventPublisher publisher;
    /** Thread pool publish bất đồng bộ (sau commit). */
    private final Executor auditExecutor;
    /** Service phát sự kiện, gắn vào message để hệ thống log tập trung phân biệt nguồn. */
    private final String serviceName;
    /** Mã ứng dụng ({@code AUDIT_CLIENT_APP.APP_CODE}) — mọi service nội bộ dùng chung một mã. */
    private final String appCode;

    private final ThreadLocal<List<AuditEventMessage>> pending = ThreadLocal.withInitial(ArrayList::new);

    public EntityAuditListener(AuditToggleService toggle,
                               AuditEventPublisher publisher,
                               @Qualifier(AuditAsyncConfig.EXECUTOR) Executor auditExecutor,
                               @Value("${spring.application.name:unknown}") String serviceName,
                               @Value("${audit.app-code:" + AuditProperties.DEFAULT_APP_CODE + "}") String appCode) {
        this.toggle = toggle;
        this.publisher = publisher;
        this.auditExecutor = auditExecutor;
        this.serviceName = serviceName;
        this.appCode = appCode;
    }

    @Override
    public void onPostInsert(PostInsertEvent event) {
        capture(event.getPersister(), event.getEntity(), event.getId(),
                AuditEventMessage.ACTION_INSERT, null, event.getState());
    }

    @Override
    public void onPostUpdate(PostUpdateEvent event) {
        capture(event.getPersister(), event.getEntity(), event.getId(),
                AuditEventMessage.ACTION_UPDATE, event.getOldState(), event.getState());
    }

    @Override
    public void onPostDelete(PostDeleteEvent event) {
        capture(event.getPersister(), event.getEntity(), event.getId(),
                AuditEventMessage.ACTION_DELETE, event.getDeletedState(), null);
    }

    private void capture(EntityPersister persister, Object entity, Object id,
                         String action, Object[] oldState, Object[] newState) {
        try {
            String entityName = Hibernate.getClass(entity).getSimpleName();
            if (EXCLUDED.contains(entityName) || !toggle.isOn(entityName, action)) {
                return;
            }

            AuditEventMessage event = AuditEventMessage.builder()
                    .eventId(UUID.randomUUID().toString())
                    .schemaVersion(AuditEventMessage.CURRENT_SCHEMA_VERSION)
                    .appCode(appCode)
                    .serviceName(serviceName)
                    .actionDatetime(LocalDateTime.now(ZoneId.systemDefault()))
                    .userId(SecurityUtils.getUserIdentifier())
                    .ipAddress(clientIp())
                    .uriPath(uriPath())
                    .action(action)
                    .rowid(id == null ? null : String.valueOf(id))
                    .tableName(resolveTableName(persister, entity, entityName))
                    .listField(buildFields(persister, action, oldState, newState))
                    .build();
            enqueue(event);
        } catch (Exception ex) {
            // không bao giờ làm vỡ transaction nghiệp vụ vì lỗi ghi log
            log.warn("Audit capture failed for action={}: {}", action, ex.getMessage());
        }
    }

    /**
     * Tạo danh sách cột thay đổi (UPDATE: chỉ cột đổi; INSERT: new; DELETE: old).
     * Bỏ association/collection và thuộc tính {@code @Formula} (không phải cột DB).
     * {@code fieldName} là TÊN CỘT DB, không phải tên thuộc tính Java.
     */
    private List<AuditFieldChange> buildFields(EntityPersister persister, String action,
                                               Object[] oldState, Object[] newState) {
        String[] names = persister.getPropertyNames();
        Type[] types = persister.getPropertyTypes();
        List<AuditFieldChange> fields = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            Object oldVal = oldState == null ? null : oldState[i];
            Object newVal = newState == null ? null : newState[i];
            toFieldChange(persister, names[i], types[i], action, oldVal, newVal).ifPresent(fields::add);
        }
        return fields;
    }

    /** Rỗng nếu thuộc tính không phải cột ghi vết (association/collection/formula, hoặc UPDATE không đổi). */
    private Optional<AuditFieldChange> toFieldChange(EntityPersister persister, String name, Type type,
                                                     String action, Object oldVal, Object newVal) {
        if (type.isAssociationType() || type.isCollectionType()) {
            return Optional.empty();
        }
        AttributeMapping mapping = persister.findAttributeMapping(name);
        if (mapping instanceof SelectableMapping sm && sm.isFormula()) {
            return Optional.empty();
        }
        if (AuditEventMessage.ACTION_UPDATE.equals(action) && Objects.equals(oldVal, newVal)) {
            return Optional.empty(); // chỉ ghi cột thực sự thay đổi
        }
        return Optional.of(AuditFieldChange.builder()
                .fieldName(resolveColumnName(mapping, name))
                .fieldValue(oldVal)
                .newFieldValue(newVal)
                .build());
    }

    /** Tên cột vật lý (đã qua naming strategy); không xác định được thì lùi về tên thuộc tính. */
    private String resolveColumnName(AttributeMapping mapping, String propertyName) {
        return toDbIdentifier(mapping instanceof SelectableMapping sm
                ? sm.getSelectionExpression()
                : camelToSnake(propertyName));
    }

    /** Tên bảng vật lý Hibernate đang ghi; persister lạ thì lùi về {@code @Table}, rồi tên class. */
    private String resolveTableName(EntityPersister persister, Object entity, String fallback) {
        if (persister instanceof AbstractEntityPersister aep && aep.getTableName() != null) {
            return toDbIdentifier(aep.getTableName());
        }
        Table table = Hibernate.getClass(entity).getAnnotation(Table.class);
        return toDbIdentifier((table != null && !table.name().isBlank()) ? table.name() : camelToSnake(fallback));
    }

    /** Giống CamelCaseToUnderscoresNamingStrategy mặc định của Spring ({@code approvalStatus} → {@code approval_Status}). */
    private static String camelToSnake(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2");
    }

    /**
     * Đưa về đúng dạng Oracle lưu trong data dictionary: bỏ tiền tố schema, bỏ dấu nháy, viết HOA
     * (định danh không nháy Oracle luôn lưu HOA — {@code @Table(name = "thread_app")} là {@code THREAD_APP}).
     */
    private static String toDbIdentifier(String name) {
        String bare = name.substring(name.lastIndexOf('.') + 1).replace("\"", "").replace("`", "");
        return bare.toUpperCase(Locale.ROOT);
    }

    private String clientIp() {
        HttpServletRequest req = currentRequest();
        if (req == null) {
            return null;
        }
        String xff = req.getHeader("X-Forwarded-For");
        return (xff != null && !xff.isBlank()) ? xff.split(",")[0].trim() : req.getRemoteAddr();
    }

    private String uriPath() {
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getRequestURI();
    }

    private HttpServletRequest currentRequest() {
        RequestAttributes attr = RequestContextHolder.getRequestAttributes();
        return (attr instanceof ServletRequestAttributes sra) ? sra.getRequest() : null;
    }

    /** Gom vào ThreadLocal; publish sau commit. Nếu không có transaction thì publish ngay. */
    private void enqueue(AuditEventMessage event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            List<AuditEventMessage> list = pending.get();
            if (list.isEmpty()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        // CHỈ chạy khi toàn bộ transaction đã commit -> gom mọi thay đổi rồi publish 1 lượt,
                        // bất đồng bộ trên auditExecutor (không chặn/không ảnh hưởng luồng nghiệp vụ).
                        List<AuditEventMessage> snapshot = new ArrayList<>(pending.get());
                        if (!snapshot.isEmpty()) {
                            submitAsync(snapshot);
                        }
                    }

                    @Override
                    public void afterCompletion(int status) {
                        // rollback hoặc commit đều dọn buffer; rollback -> afterCommit không chạy -> không phát gì
                        pending.remove();
                    }
                });
            }
            list.add(event);
        } else {
            // không có transaction: publish luôn nhưng vẫn bất đồng bộ
            submitAsync(List.of(event));
        }
    }

    private void submitAsync(List<AuditEventMessage> events) {
        try {
            auditExecutor.execute(() -> publisher.publish(events));
        } catch (Exception ex) {
            // executor từ chối (cực hiếm) cũng không được làm hỏng luồng nghiệp vụ
            log.warn("Cannot submit {} audit event(s) to executor: {}", events.size(), ex.getMessage());
        }
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }
}
