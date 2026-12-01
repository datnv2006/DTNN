package com.fis.log.config;

import com.fis.audit.config.AuditConsumerConfig;
import com.fis.logging.processor.config.HttpLogKafkaConfig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Canh giữ cấu hình consumer của log-service trong {@code backend.yml}.
 *
 * <p>Đây là <b>nửa "bật"</b> của bất biến "đúng MỘT service consume mỗi topic". Nửa "tắt" nằm ở
 * {@code category-service/src/test/java/com/fis/category/config/AuditConfigConsistencyTest.java}.
 * Bật cả hai nơi thì Kafka chia partition giữa 2 writer — mỗi bên ghi một phần dữ liệu, và
 * <b>không có lỗi nào lộ ra</b>: cả 2 service vẫn healthy, pipeline vẫn xanh, chỉ có log bị thiếu.</p>
 *
 * <p>Tên connection bị lặp ở 3 chỗ độc lập cho mỗi luồng (khai connection trong
 * {@code messaging.kafka.*}, cờ chọn KafkaTemplate của producer, và hằng số compile-time dựng tên
 * bean listener container factory). Lệch chỗ nào cũng chỉ lộ ra lúc chạy thật.</p>
 *
 * @since 07/09/2026
 */
class LogConsumerConfigConsistencyTest {

    private static Map<String, Object> backendYml;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void loadYml() throws Exception {
        try (InputStream in = LogConsumerConfigConsistencyTest.class.getResourceAsStream("/backend.yml")) {
            assertThat(in).as("không đọc được backend.yml trên test classpath").isNotNull();
            backendYml = new Yaml().loadAs(in, Map.class);
        }
    }

    @Test
    @DisplayName("log-service bật consumer + API cho CẢ HAI luồng audit và http log")
    void bat_consumer_va_api_ca_hai_luong() {
        assertThat(nested("audit", "consumer", "enabled"))
                .as("thiếu -> AuditEventKafkaListener không được tạo, audit_log không ai ghi")
                .isEqualTo(true);
        assertThat(nested("audit", "api", "enabled"))
                .as("thiếu -> /audit-log/* và /audit-config/* trả 404")
                .isEqualTo(true);
        assertThat(nested("logging", "processor", "kafka", "consumer", "enabled"))
                .as("thiếu -> HttpLogKafkaListener + HttpLogMongoWriter không được tạo")
                .isEqualTo(true);
        assertThat(nested("logging", "processor", "api", "enabled"))
                .as("thiếu -> /http-exchange-log/* trả 404")
                .isEqualTo(true);
    }

    @Test
    @DisplayName("Tên connection khớp hằng số compile-time của hai library")
    void connection_khop_hang_so_java() {
        assertThat(nested("audit", "kafka", "connection"))
                .as("lệch -> 'Kafka connection not found' lúc khởi động")
                .isEqualTo(AuditConsumerConfig.CONNECTION);
        assertThat(nested("logging", "processor", "kafka", "connection"))
                .isEqualTo(HttpLogKafkaConfig.CONNECTION);
    }

    @Test
    @DisplayName("messaging.kafka khai đủ cả hai connection và bật consumer của chúng")
    void messaging_khai_du_hai_connection() {
        Map<String, Object> kafka = nestedMap("messaging", "kafka");

        assertThat(kafka)
                .as("thiếu khai báo -> không có ListenerContainerFactory tương ứng")
                .containsKeys(AuditConsumerConfig.CONNECTION, HttpLogKafkaConfig.CONNECTION);

        assertThat(nested("messaging", "kafka", AuditConsumerConfig.CONNECTION, "consumer", "enabled"))
                .isEqualTo(true);
        assertThat(nested("messaging", "kafka", HttpLogKafkaConfig.CONNECTION, "consumer", "enabled"))
                .isEqualTo(true);
    }

    @Test
    @DisplayName("Topic phía producer khớp topic khai trong messaging.kafka.<conn>.topics")
    void topic_khop_giua_producer_va_khai_bao() {
        // Tên topic có dấu chấm phải khai dạng "[ten.topic]" — khai trần thì Spring bind ra map topics
        // RỖNG và create-topics-on-startup không tạo gì (DEV chạy 1 partition tới 14/10/2026).
        assertThat(nestedMap("messaging", "kafka", AuditConsumerConfig.CONNECTION, "topics"))
                .containsKey("[" + nested("audit", "kafka", "topic") + "]");
        assertThat(nestedMap("messaging", "kafka", HttpLogKafkaConfig.CONNECTION, "topics"))
                .containsKey("[" + nested("logging", "processor", "kafka", "topic") + "]");
    }

    @Test
    @DisplayName("DLQ audit: connection khai đủ, value = String, topic DLQ được tạo")
    void dlq_audit_khop_giua_consumer_va_khai_bao() {
        // Lệch tên connection -> MessagingClientRegistry.kafka(name) ném lỗi trong publish(); publisher
        // nuốt lỗi và chỉ còn 1 dòng ERROR -> bản tin bị chặn MẤT LUÔN mà không ai biết.
        Object connection = nested("audit", "consumer", "dlq-connection");
        assertThat(connection).as("thiếu audit.consumer.dlq-connection").isNotNull();
        assertThat(nested("messaging", "kafka", connection.toString(), "producer", "value-serializer"))
                .as("DLQ phải serialize value bằng String để giữ NGUYÊN VĂN JSON hỏng")
                .isEqualTo("org.apache.kafka.common.serialization.StringSerializer");
        assertThat(nestedMap("messaging", "kafka", connection.toString(), "topics"))
                .containsKey("[" + nested("audit", "consumer", "dlq-topic") + "]");
    }

    @Test
    @DisplayName("group-id: MẶC ĐỊNH giữ nguyên tên cũ, nhưng cho đổi bằng biến môi trường")
    void giu_nguyen_group_id_cu_nhung_cho_override() {
        // Hai yêu cầu ĐỐI NGHỊCH, phải thoả cả hai:
        //
        // 1. Mặc định PHẢI là tên cũ của category-service. Đổi tên group = consumer mới coi như
        //    group mới -> với auto-offset-reset=earliest nó đọc LẠI toàn bộ retention 7d và ghi
        //    trùng vào Mongo (chỉ được cứu nhờ _id idempotent, nhưng vẫn tốn cả một lượt quét).
        //
        // 2. PHẢI cho đổi bằng biến môi trường. Cả 2 topic thực tế chỉ có 1 PARTITION (đo trên
        //    broker .72 ngày 2026-09-09), nên group chỉ nhận ĐÚNG MỘT thành viên. Ai chạy
        //    log-service ở máy cá nhân trỏ vào Kafka dùng chung mà giữ nguyên tên group thì
        //    rebalance đưa partition cho MỘT bên, bên còn lại nhận 0 partition và KHÔNG ghi gì —
        //    im lặng, cả 2 bên đều healthy. Đã xảy ra thật (2026-09-08: thành viên group báo host
        //    /10.15.181.6 chứ không phải .72).
        //
        // Hardcode tên trần thì mất (2); bỏ hẳn giá trị mặc định thì mất (1).
        assertGroupId(AuditConsumerConfig.CONNECTION, "AUDIT_CONSUMER_GROUP", "dtnn-audit-log");
        assertGroupId(HttpLogKafkaConfig.CONNECTION, "HTTP_LOG_CONSUMER_GROUP", "dtnn-http-log");
    }

    private void assertGroupId(String connection, String envVar, String defaultGroup) {
        Object raw = nested("messaging", "kafka", connection, "consumer", "group-id");
        assertThat(raw).as("thiếu group-id của connection %s", connection).isNotNull();
        assertThat(raw)
                .as("group-id của %s phải là placeholder ${%s:%s} — hardcode tên trần thì người "
                        + "chạy local không có cách nào tránh giật partition của bản đã deploy",
                        connection, envVar, defaultGroup)
                .hasToString("${" + envVar + ":" + defaultGroup + "}");
    }

    @Test
    @DisplayName("Mọi consumer Kafka đang bật phải khai group-id tường minh")
    void moi_consumer_phai_khai_group_id() {
        nestedMap("messaging", "kafka").forEach((name, raw) -> {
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
                            + "'fis-default' của fis-messaging, và mọi consumer quên khai sẽ dồn chung "
                            + "một group nên rebalance của cái này làm cái kia ngừng đọc dù khác topic", name)
                    .isNotNull();
            assertThat(groupId.toString())
                    .as("messaging.kafka.%s.consumer.group-id không được để mặc định của lib", name)
                    .isNotBlank()
                    .isNotEqualTo("fis-default");
        });
    }

    @Test
    @DisplayName("Có message key auditLog/auditConfig — 6 key này KHÔNG nằm trong library")
    void co_message_key_cua_audit() throws Exception {
        // fis-audit ném NotFoundException("auditLog.notFound") nhưng KHÔNG bundle file properties.
        // Service nào bật audit.api.enabled mà thiếu key thì người dùng thấy raw key thay vì câu tiếng Việt.
        for (String file : new String[]{"/messages/messages.properties", "/messages/messages_vi.properties"}) {
            try (InputStream in = LogConsumerConfigConsistencyTest.class.getResourceAsStream(file)) {
                assertThat(in).as("thiếu %s", file).isNotNull();
                String content = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
                assertThat(content)
                        .as("%s phải có key auditLog.notFound", file)
                        .contains("auditLog.notFound=");
                assertThat(content)
                        .as("%s phải có key auditConfig.notFound", file)
                        .contains("auditConfig.notFound=");
                assertThat(content)
                        .as("%s phải có key auditClientApp.* (màn Ứng dụng ghi log)", file)
                        .contains("auditClientApp.notFound=", "auditClientApp.validation.internalLocked=",
                                "auditClientApp.delete.success=");
            }
        }
    }


    @Test
    @DisplayName("Không khai messaging.rabbit thì PHẢI tắt health indicator rabbit")
    void tat_health_rabbit_khi_khong_khai_messaging_rabbit() throws Exception {
        // BẪY ĐÃ SẬP THẬT 2026-09-08 (deploy đầu tiên, RestartCount=1, crash-loop):
        // spring-boot-starter-amqp có trên classpath qua fis-messaging, nên actuator tự bật
        // RabbitHealthContributorAutoConfiguration. Auto-config đó gom mọi bean RabbitTemplate/
        // ConnectionFactory rồi Assert.notEmpty. log-service KHÔNG khai messaging.rabbit nên
        // fis-messaging không tạo bean nào -> list rỗng -> service SẬP LÚC KHỞI ĐỘNG với
        //   IllegalArgumentException: 'beans' must not be empty
        //
        // `./gradlew build` KHÔNG bắt được vì unit test không dựng Spring context. Test này canh
        // bằng chính cấu hình: hai khoá phải nhất quán với nhau.
        boolean khaiRabbit = ((Map<?, ?>) nested("messaging", "kafka")) != null
                && ((Map<?, ?>) backendYml.get("messaging")).containsKey("rabbit");

        Map<String, Object> app;
        try (InputStream in = LogConsumerConfigConsistencyTest.class.getResourceAsStream("/application.yml")) {
            assertThat(in).as("không đọc được application.yml trên test classpath").isNotNull();
            app = new Yaml().loadAs(in, Map.class);
        }
        Object health = deep(app, "management", "health", "rabbit", "enabled");

        if (khaiRabbit) {
            return; // có khai Rabbit -> auto-config có bean, không cần tắt
        }
        assertThat(health)
                .as("KHÔNG khai messaging.rabbit mà cũng KHÔNG đặt management.health.rabbit.enabled=false "
                        + "-> RabbitHealthContributorAutoConfiguration sẽ ném 'beans must not be empty' "
                        + "và service sập lúc khởi động (đã dính 2026-09-08)")
                .isEqualTo(false);
    }

    @Test
    @DisplayName("Phải khai TƯỜNG MINH thời hạn lưu log, và phải là giá trị hợp lệ")
    void khai_tuong_minh_thoi_han_luu_log() {
        // Mặc định trong LoggingProcessorProperties.Retention đã đủ để chạy, nhưng thời hạn lưu
        // log là quyết định VẬN HÀNH: phải đọc thấy ngay trong backend.yml, không phải đi tìm
        // trong mã nguồn library. Test này chặn việc ai đó gỡ khối đó ra cho gọn.
        assertThat(nested("logging", "processor", "retention", "enabled"))
                .as("tắt/thiếu -> không có index TTL, http_exchange_log tăng vô hạn "
                        + "(đã 444.398 doc / 168MB tính cả index, +27k/ngày — đo DEV 2026-09-09)")
                .isEqualTo(true);

        for (String key : new String[]{"http-exchange-log", "access-log"}) {
            Object value = nested("logging", "processor", "retention", key);
            assertThat(value)
                    .as("thiếu logging.processor.retention.%s", key)
                    .isNotNull();
            // Spring parse "30d" thành Duration. Để số trần (30) thì nó hiểu là 30 MILLIGIÂY và
            // TTL xoá sạch collection ngay lần quét đầu — sai im lặng, nên chặn ở đây.
            assertThat(value.toString())
                    .as("logging.processor.retention.%s phải có đơn vị (vd 30d). Số trần bị hiểu là "
                            + "MILLIGIÂY -> TTL xoá sạch collection ngay lần quét đầu", key)
                    .matches("^[0-9]+(ms|s|m|h|d)$");
        }
    }

    @Test
    @DisplayName("Index TTL KHÔNG được trùng tên với 4 compound index đang có")
    void ten_index_ttl_khong_trung_compound_index() throws Exception {
        // TTL chỉ chạy trên index MỘT FIELD. Nếu ai đó đặt tên index TTL trùng một compound index
        // đang có thì LogRetentionConfig thấy "index đã tồn tại", gọi collMod, MongoDB gắn
        // expireAfterSeconds vào compound index đó và BỎ QUA IM LẶNG — nhìn log tưởng đã có TTL.
        String entity = readHttpExchangeLogSource();
        if (entity == null) {
            return; // chạy từ jar (không có source tree) -> bỏ qua, không làm build đỏ
        }
        assertThat(entity)
                .as("HttpExchangeLog đã có compound index tên ix_http_ttl_started -> đổi tên index TTL "
                        + "trong LogRetentionConfig, không thì TTL bị MongoDB bỏ qua im lặng")
                .doesNotContain("name = \"ix_http_ttl_started\"");
    }

    /** {@code null} nếu không tìm thấy cây mã nguồn (vd chạy test từ jar). */
    private String readHttpExchangeLogSource() throws Exception {
        java.nio.file.Path file = java.nio.file.Paths.get("").toAbsolutePath()
                .resolve("../library/fis-logging-processor/src/main/java/"
                        + "com/fis/logging/processor/entity/HttpExchangeLog.java")
                .normalize();
        return java.nio.file.Files.exists(file) ? java.nio.file.Files.readString(file) : null;
    }

    /** Đi sâu nhưng trả null thay vì assert — dùng cho khoá có thể vắng. */
    private Object deep(Map<String, Object> root, String... path) {
        Object cur = root;
        for (String key : path) {
            if (!(cur instanceof Map<?, ?> m)) {
                return null;
            }
            cur = m.get(key);
        }
        return cur;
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
