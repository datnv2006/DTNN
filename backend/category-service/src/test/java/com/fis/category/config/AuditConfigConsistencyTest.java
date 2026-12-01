package com.fis.category.config;

import com.fis.audit.config.AuditConsumerConfig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Canh giữ tính nhất quán của cấu hình audit trong {@code backend.yml} của category-service.
 *
 * <p>Tên connection Kafka {@code "audit"} bị lặp ở BA chỗ độc lập nhau:</p>
 * <ol>
 *   <li>{@code messaging.kafka.audit} — định nghĩa connection (fis-messaging)</li>
 *   <li>{@code audit.kafka.connection} — producer dùng để chọn KafkaTemplate</li>
 *   <li>{@link AuditConsumerConfig#CONNECTION} — hằng số compile-time dựng tên bean
 *       {@code kafkaListenerContainerFactory#string#audit} cho {@code @KafkaListener}</li>
 * </ol>
 *
 * <p>Lệch bất kỳ chỗ nào thì service chết lúc khởi động ({@code No bean named ...}) hoặc
 * {@code Kafka connection not found}. Cả hai đều chỉ lộ ra khi chạy thật, không có gì bắt được lúc
 * compile — nên chốt bằng test này.</p>
 *
 * <p>Cũng kiểm luôn cụm cờ bật/tắt. <b>Sửa 2026-09-07:</b> trước đây category-service là service
 * DUY NHẤT vừa consume vừa mở API nên cả ba cờ phải cùng bật ở đây; nay vai trò đó đã chuyển sang
 * {@code log-service}, nên ở đây phải là producer-only. Bất biến cần giữ là <b>đúng MỘT</b> service
 * consume mỗi topic — test này canh nửa "tắt", bản sao ở {@code log-service} canh nửa "bật".</p>
 *
 * <p>Và mọi connection Kafka đang bật consumer đều phải khai {@code group-id} tường minh (áp cho cả
 * {@code httplog}, không riêng {@code audit}).</p>
 *
 * @since 11/08/2026
 */
class AuditConfigConsistencyTest {

    private static Map<String, Object> backendYml;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void loadYml() throws Exception {
        try (InputStream in = AuditConfigConsistencyTest.class.getResourceAsStream("/backend.yml")) {
            assertThat(in).as("không đọc được backend.yml trên test classpath").isNotNull();
            backendYml = new Yaml().loadAs(in, Map.class);
        }
    }

    @Test
    @DisplayName("audit.kafka.connection khớp AuditConsumerConfig.CONNECTION")
    void connection_khop_hang_so_java() {
        assertThat(nested("audit", "kafka", "connection"))
                .as("producer chọn KafkaTemplate theo tên này; lệch -> 'Kafka connection not found'")
                .isEqualTo(AuditConsumerConfig.CONNECTION);
    }

    @Test
    @DisplayName("messaging.kafka có khai đúng connection mang tên đó")
    void messaging_khai_connection_audit() {
        assertThat(nestedMap("messaging", "kafka"))
                .as("thiếu khai báo -> không có KafkaTemplate/ListenerContainerFactory cho audit")
                .containsKey(AuditConsumerConfig.CONNECTION);
    }

    @Test
    @DisplayName("Tên bean listener container factory dựng đúng dạng fis-messaging đăng ký")
    void ten_bean_listener_factory_dung_dang() {
        // KafkaNamedBeansRegistrar đăng ký bean theo mẫu 'kafkaListenerContainerFactory#string#<id>'
        assertThat("kafkaListenerContainerFactory#string#" + AuditConsumerConfig.CONNECTION)
                .isEqualTo(AuditConsumerConfig.LISTENER_CONTAINER_FACTORY);
    }

    @Test
    @DisplayName("Topic phía producer khớp topic khai trong messaging.kafka.audit.topics")
    void topic_khop_giua_producer_va_khai_bao() {
        String producerTopic = (String) nested("audit", "kafka", "topic");
        Map<String, Object> declared = nestedMap("messaging", "kafka", AuditConsumerConfig.CONNECTION, "topics");

        assertThat(producerTopic).isNotBlank();
        // Tên có dấu chấm phải khai dạng "[ten.topic]" — khai trần thì Spring bind ra map topics RỖNG,
        // create-topics-on-startup không tạo gì (DEV chạy 1 partition tới 14/10/2026).
        assertThat(declared)
                .as("topic tạo lúc khởi động phải đúng topic producer gửi vào, khai dạng \"[ten.topic]\"")
                .containsKey("[" + producerTopic + "]");
    }

    @Test
    @DisplayName("category-service là producer + API audit-config, KHÔNG phải consumer Kafka")
    void khong_phai_consumer_kafka() {
        // 2026-09-07: vai trò consumer chuyển sang log-service, bất biến "đúng MỘT service consume"
        // vẫn giữ nguyên (nửa còn lại: log-service assert consumer=true). Bật lại consumer ở đây mà
        // quên tắt bên kia thì Kafka chia partition giữa 2 writer -> mỗi bên ghi một phần, KHÔNG có
        // lỗi nào lộ ra.
        assertThat(nested("audit", "enabled"))
                .as("vẫn phải là producer: entity của category-service cần được audit")
                .isEqualTo(true);
        assertThat(nested("audit", "consumer", "enabled"))
                .as("consumer audit thuộc log-service — xem log-service/src/main/resources/backend.yml")
                .isEqualTo(false);
        assertThat(nested("audit", "api", "enabled"))
                .as("API /audit-log + /audit-config bật song song với log-service")
                .isEqualTo(true);
        assertThat(nested("messaging", "kafka", AuditConsumerConfig.CONNECTION, "consumer", "enabled"))
                .as("connection audit chỉ dùng để PHÁT ở service này")
                .isEqualTo(false);
    }

    @Test
    @DisplayName("Consumer log HTTP cũng đã chuyển sang log-service")
    void khong_con_consume_log_http() {
        assertThat(nested("logging", "processor", "kafka", "enabled"))
                .as("vẫn publish log HTTP của chính mình lên topic")
                .isEqualTo(true);
        assertThat(nested("logging", "processor", "kafka", "consumer", "enabled"))
                .as("consumer log HTTP thuộc log-service")
                .isEqualTo(false);
        assertThat(nested("logging", "processor", "api", "enabled"))
                .as("API /http-exchange-log thuộc log-service")
                .isEqualTo(false);
        assertThat(nested("messaging", "kafka", "httplog", "consumer", "enabled"))
                .isEqualTo(false);
    }

    @Test
    @DisplayName("Mọi consumer Kafka đang bật phải khai group-id tường minh, không rơi về mặc định lib")
    void moi_consumer_phai_khai_group_id() {
        Map<String, Object> connections = nestedMap("messaging", "kafka");

        connections.forEach((name, raw) -> {
            if (!(raw instanceof Map<?, ?> conn)) {
                return;
            }
            Object consumer = conn.get("consumer");
            if (!(consumer instanceof Map<?, ?> cons) || !Boolean.TRUE.equals(cons.get("enabled"))) {
                return; // connection chỉ dùng để phát thì không cần group-id
            }
            Object groupId = cons.get("group-id");

            assertThat(groupId)
                    .as("messaging.kafka.%s.consumer bật nhưng KHÔNG khai group-id — sẽ rơi về mặc định "
                            + "'fis-default' của fis-messaging: tên vô nghĩa khi soi consumer group/lag, "
                            + "và mọi consumer quên khai sẽ dồn chung một group nên rebalance của cái này "
                            + "làm cái kia ngừng đọc dù khác topic", name)
                    .isNotNull();
            assertThat(groupId.toString())
                    .as("messaging.kafka.%s.consumer.group-id không được để là mặc định của lib", name)
                    .isNotBlank()
                    .isNotEqualTo("fis-default");
        });
    }

    // region Helpers

    private Object nested(String... path) {
        Object cur = backendYml;
        for (String key : path) {
            assertThat(cur).as("thiếu nhánh cấu hình trước '%s'", key).isInstanceOf(Map.class);
            cur = ((Map<?, ?>) cur).get(key);
            assertThat(cur).as("thiếu khóa '%s'", key).isNotNull();
        }
        return cur;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> nestedMap(String... path) {
        Object value = nested(path);
        assertThat(value).isInstanceOf(Map.class);
        return (Map<String, Object>) value;
    }

    // endregion
}
