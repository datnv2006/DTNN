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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Canh giữ điều kiện <b>lỗi khi đọc cấu hình audit KHÔNG được làm chết giao dịch nghiệp vụ</b>.
 *
 * <p>Cùng cái bẫy của sự cố 2026-08-12 ({@code AuditToggleServiceWarmUpTest}) nhưng ở chỗ phát khác
 * và hậu quả nặng hơn. {@code EntityAuditListener} gọi {@code isOn()} TRONG transaction nghiệp vụ
 * của người dùng. Khi Redis lỗi, {@code isOn()} rơi xuống nhánh {@code repository.findByEntityName};
 * nếu bảng {@code AUDIT_CONFIG} chưa tồn tại thì lỗi SQL đánh dấu transaction {@code rollback-only}.
 * {@code capture()} có try/catch nên nuốt được exception, nhưng GIAO DỊCH NGHIỆP VỤ vẫn chết ở bước
 * commit với {@code UnexpectedRollbackException} — người dùng mất dữ liệu vừa nhập chỉ vì lỗi ghi vết.</p>
 *
 * <p><b>Unit test với mock KHÔNG bắt được</b> — mock repository không đánh dấu transaction
 * rollback-only. Phải có transaction manager thật + lỗi SQL thật, nên test này dùng
 * {@code @DataJpaTest} + H2 với {@code ddl-auto=none} để tái hiện {@code ORA-00942} của Oracle.</p>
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
class AuditToggleServiceIsOnTest {

    @TestConfiguration
    static class BeanConfig {

        @Bean
        AuditToggleServiceImpl auditToggleService(AuditConfigRepository repository) {
            // Redis ném lỗi -> ép isOn() đi vào nhánh fallback DB, chính là nhánh nguy hiểm
            RedisHelper redis = mock(RedisHelper.class);
            when(redis.setIsMember(anyString(), any()))
                    .thenThrow(new IllegalStateException("redis down"));
            return new AuditToggleServiceImpl(redis, repository);
        }
    }

    @Autowired
    private AuditToggleServiceImpl service;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("isOn() lỗi cả Redis lẫn DB vẫn KHÔNG làm hỏng transaction nghiệp vụ bao ngoài")
    // NOT_SUPPORTED để @DataJpaTest không bọc sẵn transaction — test tự mở transaction "nghiệp vụ"
    // bằng TransactionTemplate, mô phỏng đúng đường EntityAuditListener chạy trong production.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void isOn_khong_lam_hong_transaction_nghiep_vu() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        assertThatCode(() -> tx.execute(status -> {
            // EntityAuditListener.capture() bọc try/catch quanh isOn(); mô phỏng y hệt
            try {
                service.isOn("Plan", "UPDATE");
            } catch (Exception ignored) {
                // nuốt như production
            }
            return null;
            // commit xảy ra ở đây. Nếu isOn() chạy chung transaction thì chỗ này ném
            // UnexpectedRollbackException -> giao dịch nghiệp vụ chết.
        })).doesNotThrowAnyException();
    }
}
