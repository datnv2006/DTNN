package com.fis.report;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;

import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Quét component như lúc khởi động (chỉ đăng ký định nghĩa bean, không dựng bean) — bắt tên bean trùng giữa package riêng của
 * service với bean của {@code com.business.common} (ApDomainCatalog, DocExecutionConfig, health…) mà unit test mock không thấy.
 */
class ComponentScanBeanNameTest {

    @Test
    void componentScanHasNoConflictingBeanNames() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registry.setAllowBeanDefinitionOverriding(false);
        ClassPathBeanDefinitionScanner scanner = new ClassPathBeanDefinitionScanner(registry);

        assertThatCode(() -> scanner.scan("com.fis.report", "com.business.common")).doesNotThrowAnyException();
    }
}
