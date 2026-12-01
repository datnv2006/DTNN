package com.fis.notify.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import com.fis.messaging.config.properties.MessagingProperties;

/**
 * Topic khai trong {@code backend.yml} phải bind ĐÚNG tên. Tên có dấu chấm khai trần ({@code dtnn.x.y:})
 * bị Spring tách thành đường dẫn lồng nhau -> map {@code topics} rỗng -> create-topics-on-startup không
 * tạo gì, mọi topic DEV chỉ 1 partition (dính tới 14/10/2026). Phải viết {@code "[dtnn.x.y]":}.
 */
class KafkaTopicDeclarationBindingTest {

    @Test
    void topicsCoDauChamBindDungTenVaSoPartition() throws Exception {
        StandardEnvironment env = new StandardEnvironment();
        new YamlPropertySourceLoader().load("backend", new ClassPathResource("backend.yml"))
                .forEach(ps -> env.getPropertySources().addLast(ps));
        Map<String, MessagingProperties.Kafka> kafka =
                Binder.get(env).bind("messaging", MessagingProperties.class).get().getKafka();

        assertThat(kafka.get("notify").getTopics()).containsOnlyKeys(
                "dtnn.notify.outbound-event", "dtnn.notify.outbound-event.dlq");
        assertThat(kafka.get("notify").getTopics().get("dtnn.notify.outbound-event").getPartitions()).isEqualTo(3);
        assertThat(kafka.get("audit").getTopics()).containsOnlyKeys("dtnn.audit.entity-change");
        assertThat(kafka.get("httplog").getTopics()).containsOnlyKeys("dtnn.log.http-exchange");
    }

    @Test
    void chayLocalMacDinhKhongThamGiaConsumerGroup() throws Exception {
        // Không đặt BACKGROUND_WORKERS_ENABLED (như máy dev) => listener không tự chạy, không giành partition DEV.
        StandardEnvironment env = new StandardEnvironment();
        new YamlPropertySourceLoader().load("backend", new ClassPathResource("backend.yml"))
                .forEach(ps -> env.getPropertySources().addLast(ps));
        MessagingProperties.Kafka notify =
                Binder.get(env).bind("messaging", MessagingProperties.class).get().getKafka().get("notify");
        assertThat(notify.getListener().getAutoStartup()).isFalse();
        assertThat(env.getProperty("notification.listener.outbound.rabbit-drain-enabled", Boolean.class)).isFalse();
        assertThat(env.getProperty("notify.retry.enabled", Boolean.class)).isFalse();
    }
}
