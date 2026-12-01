package com.fis.report.config;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Cấu hình JPA của report-service.
 *
 * <p><b>KHÔNG</b> bật {@code @EnableJpaAuditing}/{@code AuditorAware} như bản gốc: repo này
 * set 4 cột audit THỦ CÔNG ở tầng service bằng {@code CoreUtils.getUsername()} +
 * {@code LocalDateTime.now()} (CLAUDE.md §6, §11). Bật auditing ở đây sẽ tạo bộ điền giá trị
 * thứ hai, khác cách 4 service còn lại làm.</p>
 */
@Configuration
@EnableJpaRepositories(
        basePackages = "com.fis.report.repository",
        repositoryBaseClass = BaseRepositoryImpl.class
)
@EntityScan(basePackages = "com.fis.report.entity")
public class PersistenceConfig {
}
