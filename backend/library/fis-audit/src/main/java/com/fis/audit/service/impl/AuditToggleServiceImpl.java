package com.fis.audit.service.impl;

import com.fis.audit.service.AuditToggleService;
import com.fis.audit.entity.AuditConfig;
import com.fis.audit.repository.jpa.AuditConfigRepository;
import com.fis.cache.helper.RedisHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Triển khai {@link AuditToggleService} dựa trên {@code AUDIT_CONFIG} (Oracle) + Redis SET.
 *
 * <p>Member của SET có dạng {@code "<entityName>:<ACTION>"} → vừa hỗ trợ công tắc tổng
 * (entity {@code enabled='N'} không có member nào), vừa hỗ trợ bật/tắt theo từng action.</p>
 *
 * @since 30/06/2026
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "audit", name = "enabled", havingValue = "true")
public class AuditToggleServiceImpl implements AuditToggleService {

    /** Dùng chung với API quản trị ({@code AuditConfigServiceImpl}) để không lệch khóa. */
    static final String KEY = AuditToggleService.REDIS_ENABLED_SET;

    private final RedisHelper redisHelper;
    private final AuditConfigRepository repository;

    /**
     * Nạp cache khi ứng dụng sẵn sàng (DataSource/Redis đã khởi tạo xong).
     *
     * <p><b>Nuốt mọi lỗi có chủ ý.</b> Exception ném ra từ listener của {@link ApplicationReadyEvent}
     * sẽ làm cả service không khởi động được. Trường hợp thường gặp nhất: bật {@code audit.enabled=true}
     * nhưng chưa chạy {@code library/fis-audit/src/main/resources/db/audit-config-schema-oracle.sql}
     * nên bảng {@code AUDIT_CONFIG} chưa tồn tại. Hỏng cấu hình ghi vết không được phép làm sập
     * nghiệp vụ.</p>
     *
     * <p>Nạp hụt thì Redis SET {@code audit:enabled} rỗng ⇒ {@code isOn()} trả false ⇒ không ghi vết gì.
     * Suy giảm an toàn, có log ERROR để phát hiện. Sau khi tạo bảng, gọi
     * {@code POST /api/audit-config/refresh-cache} là nạp lại được mà không cần khởi động lại.</p>
     *
     * <p><b>{@code NOT_SUPPORTED} là BẮT BUỘC, không phải tối ưu.</b> Class này có
     * {@code @Transactional} ở cấp class nên nếu không khai lại, {@code warmUp()} chạy trong một
     * transaction. Lỗi SQL (vd {@code ORA-00942} khi chưa tạo {@code AUDIT_CONFIG}) làm Hibernate
     * đánh dấu transaction {@code rollback-only}; {@code catch} dưới đây bắt được exception gốc
     * NHƯNG {@code commit()} xảy ra ở proxy CGLIB — sau khi method đã return, ngoài phạm vi
     * {@code catch} — nên {@code UnexpectedRollbackException} vẫn thoát ra listener của
     * {@link ApplicationReadyEvent} và làm SẬP service. Đã xảy ra thật ngày 2026-08-12: cả 5
     * service trên 10.15.24.72 restart ~290 lần vì bảng chưa tạo. Không có transaction thì không
     * có commit ⇒ {@code catch} mới thật sự nuốt được lỗi. {@code reload()} chỉ SELECT nên không
     * cần transaction.</p>
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void warmUp() {
        try {
            // doReload(), KHÔNG gọi reload(): giữ nguyên việc chạy ngoài transaction (NOT_SUPPORTED) như đã mô tả ở trên.
            doReload();
        } catch (Exception ex) {
            log.error("Không nạp được cache audit lúc khởi động (bảng AUDIT_CONFIG đã tạo chưa?): {}"
                    + " — audit tạm thời TẮT cho mọi entity, gọi /audit-config/refresh-cache sau khi khắc phục",
                    ex.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void reload() {
        doReload();
    }

    /** Thân của {@link #reload()}, tách riêng để nội bộ gọi không đi vòng qua proxy (không đổi hành vi giao dịch). */
    private void doReload() {
        List<AuditConfig> enabled = repository.findAllEnabled();
        List<String> members = new ArrayList<>();
        for (AuditConfig c : enabled) {
            if (AuditConfig.YES.equals(c.getLogInsert())) {
                members.add(member(c.getEntityName(), "INSERT"));
            }
            if (AuditConfig.YES.equals(c.getLogUpdate())) {
                members.add(member(c.getEntityName(), "UPDATE"));
            }
            if (AuditConfig.YES.equals(c.getLogDelete())) {
                members.add(member(c.getEntityName(), "DELETE"));
            }
        }
        try {
            redisHelper.del(KEY);
            if (!members.isEmpty()) {
                redisHelper.setAdd(KEY, members.toArray());
            }
            log.info("Audit toggle cache reloaded: {} member(s)", members.size());
        } catch (Exception ex) {
            log.warn("Cannot reload audit toggle cache into Redis: {}", ex.getMessage());
        }
    }

    /**
     * {@inheritDoc}
     *
     * <p><b>{@code NOT_SUPPORTED} là BẮT BUỘC — cùng cái bẫy đã làm sập service ở {@link #warmUp()},
     * chỉ khác chỗ phát.</b> Hàm này được {@code EntityAuditListener} gọi TRONG transaction nghiệp vụ
     * của người dùng. Class có {@code @Transactional} cấp lớp nên nếu không khai lại, nhánh fallback
     * {@code repository.findByEntityName(...)} sẽ chạy trên chính transaction đó; lỗi SQL (bảng
     * {@code AUDIT_CONFIG} chưa tạo / mất quyền) đánh dấu transaction {@code rollback-only}.
     * {@code capture()} có try/catch nên nuốt được exception, nhưng GIAO DỊCH NGHIỆP VỤ vẫn chết ở
     * bước commit với {@code UnexpectedRollbackException} — hỏng nghiệp vụ chỉ vì lỗi ghi vết.</p>
     *
     * <p>Nhánh fallback chỉ chạy khi Redis lỗi, nhưng chi phí suspend transaction là không đáng kể so
     * với việc mất một giao dịch nghiệp vụ.</p>
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean isOn(String entityName, String action) {
        if (entityName == null || action == null) {
            return false;
        }
        try {
            return redisHelper.setIsMember(KEY, member(entityName, action));
        } catch (Exception ex) {
            // Redis lỗi -> fallback DB (fail-safe: vẫn ghi log nếu DB nói bật)
            return repository.findByEntityName(entityName)
                    .map(c -> enabledForAction(c, action))
                    .orElse(false);
        }
    }

    @Override
    public void toggle(String entityName, boolean enabled, String actor) {
        AuditConfig cfg = repository.findByEntityName(entityName)
                .orElseGet(() -> AuditConfig.builder()
                        .entityName(entityName)
                        .tableName(entityName)
                        .build());
        cfg.setEnabled(enabled ? AuditConfig.YES : AuditConfig.NO);
        cfg.setUpdatedBy(actor);
        repository.save(cfg);
        doReload();
    }

    private boolean enabledForAction(AuditConfig c, String action) {
        if (!AuditConfig.YES.equals(c.getEnabled())) {
            return false;
        }
        return switch (action) {
            case "INSERT" -> AuditConfig.YES.equals(c.getLogInsert());
            case "UPDATE" -> AuditConfig.YES.equals(c.getLogUpdate());
            case "DELETE" -> AuditConfig.YES.equals(c.getLogDelete());
            default -> false;
        };
    }

    private String member(String entityName, String action) {
        return entityName + ":" + action;
    }
}
