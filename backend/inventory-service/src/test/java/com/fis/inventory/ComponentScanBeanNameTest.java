package com.fis.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;

import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Quét component như lúc khởi động (chỉ đăng ký định nghĩa bean, không dựng bean) — bắt tên bean trùng mà unit test mock không
 * thấy (30/10: {@code @Component("docExecutionConfig")} của health trùng bean {@code DocExecutionConfig} ⇒ deploy DEV chết lúc
 * khởi động). Quét cả {@code com.business.common}, nơi ApDomainCatalog / DocExecutionConfig / health được khai.
 */
class ComponentScanBeanNameTest {

    @Test
    void componentScanHasNoConflictingBeanNames() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registry.setAllowBeanDefinitionOverriding(false);
        ClassPathBeanDefinitionScanner scanner = new ClassPathBeanDefinitionScanner(registry);

        assertThatCode(() -> scanner.scan("com.fis.inventory", "com.business.common")).doesNotThrowAnyException();
    }
}
