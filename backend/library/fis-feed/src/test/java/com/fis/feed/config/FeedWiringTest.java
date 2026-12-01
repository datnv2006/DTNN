package com.fis.feed.config;

import com.fis.feed.listener.DataFeedListener;
import com.fis.feed.service.FeedService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;

/** Cờ {@code feed.enabled} và tên bean — loại lỗi unit test mock không bắt (service chết lúc khởi động). */
class FeedWiringTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(FeedService.class, () -> mock(FeedService.class))
            .withUserConfiguration(DataFeedListener.class);

    @Test
    void macDinhTatThiKhongCoListener() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(DataFeedListener.class));
    }

    @Test
    void tatTuongMinhThiKhongCoListener() {
        runner.withPropertyValues("feed.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(DataFeedListener.class));
    }

    @Test
    void batThiCoListener() {
        runner.withPropertyValues("feed.enabled=true")
                .run(ctx -> assertThat(ctx).hasSingleBean(DataFeedListener.class));
    }

    @Test
    void quetComponentKhongTrungTenBean() {
        DefaultListableBeanFactory registry = new DefaultListableBeanFactory();
        registry.setAllowBeanDefinitionOverriding(false);
        ClassPathBeanDefinitionScanner scanner = new ClassPathBeanDefinitionScanner(registry);

        assertThatCode(() -> scanner.scan("com.fis.feed")).doesNotThrowAnyException();
    }
}
