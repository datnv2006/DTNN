package com.business.common.service.support;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Health {@code docExecutionConfig} (chỉ kiểm khi service khai {@link DocExecutionRequiredKeys}; không khai ⇒ UP, không đọc DB, không log lúc khởi động): DOWN khi AP_DOMAIN {@code DOC_EXECUTION_CONFIG} thiếu khoá bắt buộc của service (các bean
 * {@link DocExecutionRequiredKeys}) hoặc khoá có định dạng chặt mang giá trị sai — để deploy thiếu seed bị phát hiện ngay ở readiness
 * ({@code management.endpoint.health.group.readiness}), không đợi người dùng chạm tới khoá. Không đọc được danh mục (DB) cũng DOWN.
 */
// Tên bean phải khác bean DocExecutionConfig ("docExecutionConfig") — trùng tên làm service không khởi động được (deploy DEV
// 30/10 ConflictingBeanDefinitionException). Actuator bỏ hậu tố "HealthIndicator" ⇒ tên health vẫn là docExecutionConfig.
@Slf4j
@Component("docExecutionConfigHealthIndicator")
@ConditionalOnClass(HealthIndicator.class)
@RequiredArgsConstructor
public class DocExecutionConfigHealth implements HealthIndicator {

    private final DocExecutionConfig config;
    private final ApDomainCatalog catalog;
    private final ObjectProvider<DocExecutionRequiredKeys> requiredKeys;

    private List<String> required() {
        Set<String> all = new LinkedHashSet<>();
        requiredKeys.orderedStream().forEach(r -> all.addAll(r.keys()));
        return List.copyOf(all);
    }

    private List<String> missingTypes() {
        Set<String> all = new LinkedHashSet<>();
        requiredKeys.orderedStream().forEach(r -> all.addAll(r.apDomainTypes()));
        return all.stream().filter(t -> catalog.entries(t).isEmpty()).toList();
    }

    /** Service không khai {@link DocExecutionRequiredKeys} thì không dùng cấu hình này: UP ngay, không chạm DB. */
    private boolean unused() {
        return requiredKeys.orderedStream().findAny().isEmpty();
    }

    @Override
    public Health health() {
        if (unused()) {
            return Health.up().build();
        }
        try {
            List<String> missing = config.missingKeys(required());
            List<String> invalid = config.invalidKeys(required());
            List<String> missingTypes = missingTypes();
            if (missing.isEmpty() && invalid.isEmpty() && missingTypes.isEmpty()) {
                return Health.up().build();
            }
            return Health.down().withDetail("missing", missing).withDetail("invalid", invalid)
                    .withDetail("missingApDomainTypes", missingTypes).build();
        } catch (RuntimeException e) {
            return Health.down().withDetail("error", String.valueOf(e.getMessage())).build();
        }
    }

    /** Ghi log ERROR khoá thiếu lúc khởi động — không chặn khởi động (DB có thể chưa áp seed). */
    @EventListener(ApplicationReadyEvent.class)
    void logMissingOnStartup() {
        if (unused()) {
            return;
        }
        try {
            List<String> missing = config.missingKeys(required());
            if (!missing.isEmpty()) {
                log.error("Thiếu cấu hình DOC_EXECUTION_CONFIG ({} khoá) — các thao tác đọc khoá này sẽ báo lỗi: {}",
                        missing.size(), missing);
            }
            List<String> missingTypes = missingTypes();
            if (!missingTypes.isEmpty()) {
                log.error("Thiếu danh mục AP_DOMAIN (TYPE chưa có dòng hiệu lực): {}", missingTypes);
            }
        } catch (RuntimeException e) {
            log.error("Không đọc được DOC_EXECUTION_CONFIG lúc khởi động: {}", e.getMessage());
        }
    }
}
