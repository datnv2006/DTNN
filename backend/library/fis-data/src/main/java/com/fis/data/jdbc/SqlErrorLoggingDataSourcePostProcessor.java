package com.fis.data.jdbc;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * Bọc mọi bean {@link DataSource} bằng {@link SqlErrorLoggingDataSource} — service nào dùng fis-data cũng log được câu
 * SQL chết mà không phải sửa gì. Chạy SAU khởi tạo bean (sau khi Hikari đã bind {@code spring.datasource.hikari.*}).
 * <ul>
 *   <li>{@code fis.data.sql-error-log.enabled=false} — tắt hẳn</li>
 *   <li>{@code fis.data.sql-error-log.binds=true} — ghi GIÁ TRỊ tham số; mặc định chỉ ghi kiểu:độ dài (dữ liệu cá nhân)</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(prefix = "fis.data.sql-error-log", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SqlErrorLoggingDataSourcePostProcessor implements BeanPostProcessor, EnvironmentAware {

    private SqlErrorLoggingProxies.Options options = SqlErrorLoggingProxies.Options.MASKED;

    @Override
    public void setEnvironment(@NonNull Environment environment) {
        boolean showValues = environment.getProperty("fis.data.sql-error-log.binds", Boolean.class, false);
        this.options = new SqlErrorLoggingProxies.Options(showValues);
    }

    @Override
    public Object postProcessAfterInitialization(@NonNull Object bean, @NonNull String beanName) {
        if (bean instanceof DataSource ds && !(bean instanceof SqlErrorLoggingDataSource)) {
            return new SqlErrorLoggingDataSource(ds, options);
        }
        return bean;
    }
}
