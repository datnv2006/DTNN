package com.fis.datapermission.hibernate;

import com.fis.datapermission.spi.DataPermissionResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Đăng ký {@link DataPermissionStatementInspector} vào Hibernate (áp cho EntityManagerFactory mặc định
 * của mỗi service dùng library này). Bean được quét qua ComponentScanConfig (com.fis.datapermission).
 *
 * <p>Resolver được truyền dạng {@link ObjectProvider} (lazy) — bắt buộc, vì resolver phụ thuộc
 * repository -> EntityManagerFactory -> chính customizer này: inject trực tiếp sẽ tạo vòng phụ thuộc.
 * Service không cung cấp bean resolver thì inspector tự no-op.
 *
 * @author system
 */
@Configuration
public class DataPermissionHibernateConfig {

    @Bean
    public HibernatePropertiesCustomizer dataPermissionStatementInspectorCustomizer(
            ObjectProvider<DataPermissionResolver> resolverProvider) {
        DataPermissionStatementInspector inspector = new DataPermissionStatementInspector(resolverProvider);
        return hibernateProperties ->
                hibernateProperties.put("hibernate.session_factory.statement_inspector", inspector);
    }
}
