package com.fis.configengine.config;

import com.fis.feed.config.FeedProperties;
import com.fis.messaging.config.properties.MessagingProperties;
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
 * Cấu hình feed của config-engine-service (rà bảo mật A1/L1/S2): connection {@code dwh} JSON thuần (không header __TypeId__),
 * Kafka sập chỉ chặn luồng feed (executor riêng, hàng đợi có trần); feed mặc định TẮT; lan can topic/connection.
 */
class FeedBackendYmlTest {

    private Binder binder() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("backend", new ClassPathResource("backend.yml"));
        MutablePropertySources mps = new MutablePropertySources();
        sources.forEach(mps::addLast);
        return new Binder(ConfigurationPropertySources.from(mps), new PropertySourcesPlaceholdersResolver(mps));
    }

    @Test
    void connectionDwhJsonThuanVaChanNgan() throws IOException {
        MessagingProperties.Kafka.Producer p = binder()
                .bind("messaging.kafka.dwh.producer", MessagingProperties.Kafka.Producer.class).get();

        assertThat(p.getAddTypeInfoHeaders()).isFalse();
        assertThat(p.getDeliveryTimeoutMs()).isNotNull().isLessThanOrEqualTo(60000);
        assertThat(p.getAcks()).isEqualTo("all");
        assertThat(binder().bind("messaging.kafka.dwh.bootstrap-servers", String.class).get()).isNotBlank();
    }

    @Test
    void feedMacDinhTatVaLanCanTopicConnection() throws IOException {
        FeedProperties f = binder().bind("feed", FeedProperties.class).get();

        assertThat(f.isEnabled()).isFalse(); // mặc định tắt, bật bằng biến môi trường FEED_ENABLED
        assertThat(f.getTopicPrefix()).isEqualTo("dtnn.dwh.");
        assertThat(f.getAllowedConnections()).containsExactly("dwh");
        assertThat(f.getAllowedTables()).hasSize(16).contains("STOCK_INVENTORY", "WAREHOUSE").doesNotContain("ITG_ENDPOINT");
        assertThat(f.getExecutor().getQueueCapacity()).isPositive();
    }

    @Test
    void apiCauHinhChiBatOCategory() throws IOException {
        boolean api = binder().bind("feed.api.enabled", Boolean.class).orElse(false);

        assertThat(api).isFalse();
    }
}
