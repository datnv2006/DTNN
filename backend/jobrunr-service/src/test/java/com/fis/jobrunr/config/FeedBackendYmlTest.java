package com.fis.jobrunr.config;

import com.fis.feed.config.FeedProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * N2: backfill chạy ở jobrunr-service nên service này PHẢI có connection {@code dwh} và khối {@code feed:} như 4 service
 * nghiệp vụ — thiếu thì cấu hình đúng chuẩn qua kiểm của publisher rồi gửi lỗi 100% ("Kafka connection not found: dwh").
 */
class FeedBackendYmlTest {

    private Binder binder() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("backend", new ClassPathResource("backend.yml"));
        MutablePropertySources mps = new MutablePropertySources();
        sources.forEach(mps::addLast);
        return new Binder(ConfigurationPropertySources.from(mps), new PropertySourcesPlaceholdersResolver(mps));
    }

    @Test
    void connectionDwhCoMatVaJsonThuan() throws IOException {
        assertThat(binder().bind("messaging.kafka.dwh.bootstrap-servers", String.class).get()).isNotBlank();
        assertThat(binder().bind("messaging.kafka.dwh.producer.add-type-info-headers", Boolean.class).get()).isFalse();
        assertThat(binder().bind("messaging.kafka.dwh.producer.acks", String.class).get()).isEqualTo("all");
        assertThat(binder().bind("messaging.kafka.dwh.consumer.enabled", Boolean.class).get()).isFalse();
    }

    @Test
    void khoiFeedKhopLanCanVaKhongBatListener() throws IOException {
        FeedProperties f = binder().bind("feed", FeedProperties.class).get();

        assertThat(f.isEnabled()).isFalse();
        assertThat(f.getTopicPrefix()).isEqualTo("dtnn.dwh.");
        assertThat(f.getAllowedConnections()).containsExactly("dwh");
        assertThat(f.getAllowedTables()).hasSize(16).doesNotContain("ITG_ENDPOINT");
    }
}
