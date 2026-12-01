package com.fis.audit.listener;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.model.audit.AuditEventMessage;
import com.fis.common.model.audit.AuditFieldChange;
import com.fis.audit.config.AuditConsumerConfig;
import com.fis.audit.document.AuditLog;
import com.fis.audit.document.ColumnLog;
import com.fis.audit.document.TableLog;
import com.fis.audit.repository.mongo.AuditLogMongoRepository;
import com.fis.audit.repository.mongo.ColumnLogMongoRepository;
import com.fis.audit.repository.mongo.TableLogMongoRepository;
import com.fis.audit.service.AuditClientAppRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Nhận sự kiện thay đổi entity từ Kafka và ghi xuống MongoDB:
 * {@code audit_log} (bản thô) + {@code table_log} (mức bảng) + {@code column_log} (diff từng cột).
 *
 * <p>Thay cho tiến trình nền watermark {@code AuditLogParser} trước đây — Kafka đã đóng vai trò hàng
 * đợi nên không cần thêm một tầng đệm nữa trong Mongo.</p>
 *
 * <h3>Chặn bản tin không hợp lệ → DLQ (từ 16/10/2026)</h3>
 * Mọi bản tin không ghi được — JSON hỏng, thiếu {@code eventId}, {@code appCode} thiếu / không có trong
 * {@code AUDIT_CLIENT_APP} / đang ngừng, {@code action} lạ, thiếu {@code tableName}/{@code rowid}, hoặc
 * lỗi khi ghi Mongo — đều được đẩy NGUYÊN VĂN sang {@code dtnn.audit.entity-change.dlq} kèm header lý do
 * ({@link AuditDeadLetterPublisher}), rồi coi như đã xử lý để không nghẽn partition. Trước đó bản tin
 * hỏng bị bỏ im lặng và lỗi Mongo được ném cho container retry rồi BỎ — cả hai đều mất vết.
 *
 * <h3>Chống trùng</h3>
 * Kafka bảo đảm <b>at-least-once</b>: consumer restart giữa lúc xử lý sẽ nhận lại message đã ghi.
 * Vì vậy mọi khóa chính đều <b>suy ra được từ {@code eventId}</b> thay vì để Mongo tự sinh:
 * <ul>
 *   <li>{@code audit_log._id = eventId}</li>
 *   <li>{@code table_log._id = eventId} — mỗi sự kiện đúng 1 dòng dữ liệu bị tác động</li>
 *   <li>{@code column_log._id = eventId + "#" + fieldName}</li>
 * </ul>
 * Nhờ vậy ghi lại lần hai (kể cả phát lại từ DLQ) là <b>upsert đè lên chính nó</b>, không sinh bản ghi rác.
 *
 * <h3>Thứ tự ghi</h3>
 * Ghi {@code table_log}/{@code column_log} <b>trước</b>, {@code audit_log} <b>sau cùng</b> — bản ghi
 * {@code audit_log} đóng vai trò cột mốc "đã xử lý xong". Chết giữa chừng thì lần chạy lại sẽ làm lại
 * từ đầu (an toàn vì mọi khóa đều tất định). Ghi ngược thứ tự sẽ khiến lần chạy lại thấy đã có
 * {@code audit_log} rồi bỏ qua, để lại diff thiếu mà không ai biết.
 *
 * @since 11/08/2026
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "audit.consumer", name = "enabled", havingValue = "true")
public class AuditEventKafkaListener {

    private static final Set<String> ACTIONS = Set.of(
            AuditEventMessage.ACTION_INSERT, AuditEventMessage.ACTION_UPDATE, AuditEventMessage.ACTION_DELETE);

    private final AuditLogMongoRepository auditLogRepository;
    private final TableLogMongoRepository tableLogRepository;
    private final ColumnLogMongoRepository columnLogRepository;
    private final ObjectMapper objectMapper;
    private final AuditClientAppRegistry appRegistry;
    private final AuditDeadLetterPublisher deadLetter;

    /**
     * Xử lý một bản tin audit.
     *
     * <p>Value nhận dạng {@code String} (không phải POJO qua {@code JsonDeserializer}) để bản tin
     * trên Kafka là JSON thuần, không kèm header {@code __TypeId__} — hệ thống ngoài không phải Java
     * vẫn phát được, và bản tin hỏng không làm vỡ deserializer của container.</p>
     *
     * @param kafkaRecord bản ghi Kafka, value là chuỗi JSON của {@link AuditEventMessage}
     */
    @KafkaListener(
            topics = "${audit.kafka.topic:dtnn.audit.entity-change}",
            containerFactory = AuditConsumerConfig.LISTENER_CONTAINER_FACTORY)
    public void onMessage(ConsumerRecord<String, String> kafkaRecord) {
        try {
            handle(kafkaRecord);
        } catch (DeadLetterUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            // Không để bay lên: container sẽ retry rồi BỎ, còn DLQ mới giữ được bản tin để phát lại.
            log.error("Lỗi ghi bản tin audit (key={}): {}", kafkaRecord.key(), ex.getMessage(), ex);
            reject(kafkaRecord, "processing-error: " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private void handle(ConsumerRecord<String, String> kafkaRecord) {
        AuditEventMessage event = parse(kafkaRecord);
        if (event == null) {
            return;
        }
        String reason = rejectReason(event);
        if (reason != null) {
            reject(kafkaRecord, reason);
            return;
        }
        String appCode = AuditClientAppRegistry.normalize(event.getAppCode());
        if (auditLogRepository.existsById(event.getEventId())) {
            // Trùng eventId của ỨNG DỤNG KHÁC (hệ thống ngoài tự sinh id lỗi / cố ý) không phải "gửi lại":
            // bỏ qua im lặng là mất vết của bên này — chặn sang DLQ để đối soát.
            String stored = tableLogRepository.findById(event.getEventId()).map(TableLog::getAppCode).orElse(null);
            if (stored != null && !stored.equals(appCode)) {
                reject(kafkaRecord, "eventId-conflict: stored-appCode=" + stored);
                return;
            }
            log.debug("Audit event {} đã xử lý, bỏ qua", event.getEventId());
            return;
        }
        writeTableLog(event);
        writeAuditLog(event, kafkaRecord.value());
    }

    /**
     * Chuyển bản tin sang DLQ. DLQ không nhận (Kafka lỗi, sai connection) thì NÉM để container giao lại
     * thay vì commit offset — nếu không bản tin chỉ còn trong một dòng log ERROR.
     */
    private void reject(ConsumerRecord<String, String> kafkaRecord, String reason) {
        if (!deadLetter.publish(kafkaRecord, reason)) {
            throw new DeadLetterUnavailableException(reason);
        }
    }

    /** @return lý do chặn (ghi vào header DLQ), hoặc {@code null} nếu bản tin hợp lệ */
    private String rejectReason(AuditEventMessage event) {
        if (isBlank(event.getEventId())) {
            return "missing-eventId";
        }
        if (isBlank(event.getAppCode())) {
            return "missing-appCode";
        }
        String appCode = AuditClientAppRegistry.normalize(event.getAppCode());
        switch (appRegistry.check(appCode)) {
            case UNKNOWN:
                return "unknown-appCode: " + appCode;
            case INACTIVE:
                return "inactive-appCode: " + appCode;
            default:
                break;
        }
        if (event.getAction() == null || !ACTIONS.contains(event.getAction())) {
            return "invalid-action: " + event.getAction();
        }
        if (isBlank(event.getTableName())) {
            return "missing-tableName";
        }
        if (isBlank(event.getRowid())) {
            return "missing-rowid";
        }
        return null;
    }

    /** Ghi mức bảng + diff từng cột. Khóa tất định theo eventId nên chạy lại không sinh bản ghi thừa. */
    private void writeTableLog(AuditEventMessage event) {
        tableLogRepository.save(TableLog.builder()
                .id(event.getEventId())
                .moduleLogId(event.getEventId())
                .appCode(AuditClientAppRegistry.normalize(event.getAppCode()))
                .tableName(event.getTableName())
                .rowId(event.getRowid())
                .actionType(event.getAction())
                .userId(event.getUserId())
                .actionDate(event.getActionDatetime())
                .build());

        List<AuditFieldChange> changes = event.getListField();
        if (changes == null || changes.isEmpty()) {
            return;
        }
        List<ColumnLog> columns = new ArrayList<>(changes.size());
        for (AuditFieldChange change : changes) {
            columns.add(ColumnLog.builder()
                    .id(event.getEventId() + "#" + change.getFieldName())
                    .tableLogId(event.getEventId())
                    .columnName(change.getFieldName())
                    .oldValue(str(change.getFieldValue()))
                    .newValue(str(change.getNewFieldValue()))
                    .build());
        }
        columnLogRepository.saveAll(columns);
    }

    /** Ghi bản thô — bước cuối, đóng vai trò cột mốc "đã xử lý xong". */
    private void writeAuditLog(AuditEventMessage event, String payload) {
        try {
            auditLogRepository.insert(AuditLog.builder()
                    .id(event.getEventId())
                    .auditDatetime(event.getActionDatetime() == null
                            ? LocalDateTime.now(ZoneId.systemDefault()) : event.getActionDatetime())
                    .auditContent(payload)
                    .syncStatus(AuditLog.SYNC_DONE)
                    .queryRowid(event.partitionKey())
                    .build());
        } catch (DuplicateKeyException ex) {
            // hai consumer cùng nhận một message (rebalance) — bên kia đã ghi xong, không phải lỗi
            log.debug("Audit event {} đã được ghi bởi luồng khác", event.getEventId());
        }
    }

    /** @return sự kiện, hoặc {@code null} nếu payload rỗng/hỏng (đã chuyển DLQ) */
    private AuditEventMessage parse(ConsumerRecord<String, String> kafkaRecord) {
        String payload = kafkaRecord.value();
        if (isBlank(payload)) {
            reject(kafkaRecord, "empty-payload");
            return null;
        }
        try {
            AuditEventMessage event = objectMapper.readValue(payload, AuditEventMessage.class);
            if (event == null) { // payload "null"
                reject(kafkaRecord, "empty-payload");
            }
            return event;
        } catch (Exception ex) {
            // JSON hỏng thì retry bao nhiêu lần cũng hỏng -> DLQ ngay, đừng để nghẽn partition
            reject(kafkaRecord, "malformed-json: " + ex.getMessage());
            return null;
        }
    }

    /** DLQ không nhận bản tin — phải để container giao lại, không được nuốt. */
    static final class DeadLetterUnavailableException extends IllegalStateException {
        DeadLetterUnavailableException(String reason) {
            super("DLQ audit không nhận bản tin (lý do gốc: " + reason + ")");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
