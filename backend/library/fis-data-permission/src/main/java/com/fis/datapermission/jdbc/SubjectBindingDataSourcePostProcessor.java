package com.fis.datapermission.jdbc;

import com.fis.datapermission.spi.DataPermissionResolver;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * {@code data-permission.bind-subject=true}: bọc mọi bean {@link DataSource} bằng {@link SubjectBindingDataSource} rồi bật
 * {@link SubjectBinding} — mệnh đề phân quyền theo user dùng {@link SubjectBinding#SUBJECT_EXPR} thay literal. Mặc định TẮT
 * (service không khai thì giữ literal như cũ).
 */
@Component
@ConditionalOnProperty(prefix = "data-permission", name = "bind-subject", havingValue = "true")
public class SubjectBindingDataSourcePostProcessor implements BeanPostProcessor, BeanFactoryAware, EnvironmentAware {

    private ObjectProvider<DataPermissionResolver> resolvers;

    @Override
    public void setBeanFactory(@NonNull BeanFactory beanFactory) throws BeansException {
        this.resolvers = beanFactory.getBeanProvider(DataPermissionResolver.class);
    }

    /** {@code data-permission.user-scope-result-cache} (mặc định bật) — xem {@link SubjectBinding#scopeResultCache()}. */
    @Override
    public void setEnvironment(@NonNull Environment environment) {
        SubjectBinding.scopeResultCache(
                environment.getProperty("data-permission.user-scope-result-cache", Boolean.class, Boolean.TRUE));
    }

    @Override
    public Object postProcessAfterInitialization(@NonNull Object bean, @NonNull String beanName) {
        if (bean instanceof DataSource ds && !(bean instanceof SubjectBindingDataSource)) {
            SubjectBinding.enable();
            return new SubjectBindingDataSource(ds, this::currentSubject);
        }
        return bean;
    }

    private String currentSubject() {
        DataPermissionResolver resolver = resolvers == null ? null : resolvers.getIfAvailable();
        if (resolver == null) {
            return null;
        }
        try {
            return resolver.currentSubject();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
