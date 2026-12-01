package com.fis.audit.service.impl;

import com.fis.audit.repository.jpa.AuditConfigRepository;
import com.fis.cache.helper.RedisHelper;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;

/**
 * Canh giữ điều kiện <b>bảng {@code AUDIT_CONFIG} chưa tồn tại thì service vẫn khởi động được</b>.
 *
 * <p>Đây là test hồi quy cho sự cố 2026-08-12: cả 5 service trên 10.15.24.72 restart ~290 lần
 * (exit 0, ~110s một vòng) vì DDL {@code audit-config-schema-oracle.sql} chưa được chạy trên
 * {@code dtnn_business}/{@code dtnn_admin}. {@code warmUp()} đã có {@code try/catch} nhưng
 * {@code @Transactional} ở cấp class làm method chạy trong transaction; lỗi SQL khiến Hibernate
 * đánh dấu {@code rollback-only}, và {@code commit()} ở proxy CGLIB — chạy SAU khi method return,
 * NGOÀI phạm vi {@code catch} — ném {@code UnexpectedRollbackException} thoát ra listener của
 * {@code ApplicationReadyEvent} ⇒ {@code SpringApplication.run()} fail ⇒ JVM chết.</p>
 *
 * <p><b>Unit test với mock repository KHÔNG bắt được lỗi này</b> — mock không đánh dấu transaction
 * rollback-only, phải có transaction manager thật + lỗi SQL thật. Vì vậy test này dùng
 * {@code @DataJpaTest} + H2 với {@code ddl-auto=none} để không có bảng nào, tái hiện đúng
 * {@code ORA-00942} của Oracle.</p>
 *
 * @since 12/08/2026
 */
@DataJpaTest
@EntityScan(basePackages = "com.fis.audit.entity")
@EnableJpaRepositories(
        basePackages = "com.fis.audit.repository.jpa",
        repositoryBaseClass = BaseRepositoryImpl.class
)
// ddl-auto=none: H2 không có bảng AUDIT_CONFIG -> query fail y như ORA-00942 trên Oracle.
@TestPropertySource(properties = "spring.jpa.hibernate.ddl-auto=none")
class AuditToggleServiceWarmUpTest {

    /**
     * Khai bean bằng {@code @Bean} thay vì component scan: {@code @ConditionalOnProperty} ở cấp
     * class không được đánh giá theo đường này nên không cần dựng thêm property {@code audit.enabled}.
     * Bean vẫn được bọc proxy {@code @Transactional} như production (BeanPostProcessor áp cho mọi bean).
     */
    @TestConfiguration
    static class BeanConfig {

        @Bean
        AuditToggleServiceImpl auditToggleService(AuditConfigRepository repository) {
            // Redis không liên quan: reload() chết ở câu SELECT trước khi chạm Redis.
            return new AuditToggleServiceImpl(mock(RedisHelper.class), repository);
        }
    }

    @Autowired
    private AuditToggleServiceImpl service;

    @Test
    @DisplayName("warmUp() không ném exception khi bảng AUDIT_CONFIG chưa tồn tại")
    // NOT_SUPPORTED để KHÔNG có transaction bao ngoài: production gọi warmUp() từ
    // ApplicationReadyEvent, lúc đó không transaction nào đang mở. @DataJpaTest mặc định bọc test
    // trong transaction — để nguyên thì propagation của warmUp() bị che, test mất ý nghĩa.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void warmUp_khong_lam_sap_service_khi_thieu_bang() {
        assertThatCode(() -> service.warmUp()).doesNotThrowAnyException();
    }
}
