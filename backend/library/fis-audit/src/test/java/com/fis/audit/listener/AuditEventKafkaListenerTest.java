package com.fis.audit.listener;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fis.audit.document.AuditLog;
import com.fis.audit.document.ColumnLog;
import com.fis.audit.document.TableLog;
import com.fis.audit.repository.mongo.AuditLogMongoRepository;
import com.fis.audit.repository.mongo.ColumnLogMongoRepository;
import com.fis.audit.repository.mongo.TableLogMongoRepository;
import com.fis.audit.service.AuditClientAppRegistry;
import com.fis.audit.service.AuditClientAppRegistry.Verdict;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link AuditEventKafkaListener}.
 *
 * <p>Trọng tâm: chống trùng bằng khóa tất định (Kafka at-least-once), thứ tự ghi
 * table_log/column_log trước - audit_log sau, và từ 16/10/2026 mọi bản tin không ghi được đều sang
 * DLQ thay vì bị bỏ im lặng (kể cả {@code appCode} thiếu / lạ / đang ngừng).</p>
 *
 * @since 11/08/2026
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditEventKafkaListenerTest {

    @Mock
    private AuditLogMongoRepository auditLogRepository;
    @Mock
    private TableLogMongoRepository tableLogRepository;
    @Mock
    private ColumnLogMongoRepository columnLogRepository;
    @Mock
    private AuditClientAppRegistry appRegistry;
    @Mock
    private AuditDeadLetterPublisher deadLetter;

    @Captor
    private ArgumentCaptor<TableLog> tableLogCaptor;
    @Captor
    private ArgumentCaptor<List<ColumnLog>> columnLogsCaptor;
    @Captor
    private ArgumentCaptor<AuditLog> auditLogCaptor;

    private AuditEventKafkaListener listener;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        listener = new AuditEventKafkaListener(auditLogRepository, tableLogRepository, columnLogRepository,
                objectMapper, appRegistry, deadLetter);
        when(appRegistry.check("FPT")).thenReturn(Verdict.ACTIVE);
        when(appRegistry.check("QLVB")).thenReturn(Verdict.INACTIVE);
        when(appRegistry.check("LA")).thenReturn(Verdict.UNKNOWN);
        when(deadLetter.publish(any(), anyString())).thenReturn(true);
        when(tableLogRepository.findById("evt-1")).thenReturn(Optional.of(TableLog.builder().appCode("FPT").build()));
    }

    @Test
    void onMessage_ghi_du_ba_collection_voi_khoa_suy_ra_tu_eventId() {
        when(auditLogRepository.existsById("evt-1")).thenReturn(false);

        listener.onMessage(consumerRecord(payload("evt-1", "fpt", "PLAN", "42")));

        verify(tableLogRepository).save(tableLogCaptor.capture());
        TableLog tableLog = tableLogCaptor.getValue();
        assertThat(tableLog.getId()).isEqualTo("evt-1");
        assertThat(tableLog.getModuleLogId()).isEqualTo("evt-1");
        // appCode lưu HOA để lọc khớp chính xác dùng được index
        assertThat(tableLog.getAppCode()).isEqualTo("FPT");
        assertThat(tableLog.getTableName()).isEqualTo("PLAN");
        assertThat(tableLog.getRowId()).isEqualTo("42");
        assertThat(tableLog.getActionType()).isEqualTo("UPDATE");
        assertThat(tableLog.getUserId()).isEqualTo("hanx4");

        verify(columnLogRepository).saveAll(columnLogsCaptor.capture());
        List<ColumnLog> columns = columnLogsCaptor.getValue();
        assertThat(columns).hasSize(2);
        // id ghép eventId#fieldName -> chạy lại là upsert đè lên chính nó, không sinh bản ghi rác
        assertThat(columns).extracting(ColumnLog::getId)
                .containsExactly("evt-1#APPROVAL_STATUS", "evt-1#NOTE");
        assertThat(columns).extracting(ColumnLog::getTableLogId).containsOnly("evt-1");
        assertThat(columns.get(0).getOldValue()).isEqualTo("DRAFT");
        assertThat(columns.get(0).getNewValue()).isEqualTo("APPROVED");
        // giá trị null giữ nguyên null, không hóa thành chuỗi "null"
        assertThat(columns.get(1).getOldValue()).isNull();

        verify(auditLogRepository).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertThat(auditLog.getId()).isEqualTo("evt-1");
        assertThat(auditLog.getSyncStatus()).isEqualTo(AuditLog.SYNC_DONE);
        assertThat(auditLog.getQueryRowid()).isEqualTo("PLAN#42");
        // giữ nguyên chuỗi JSON gốc để đối chiếu / replay
        assertThat(auditLog.getAuditContent()).contains("\"eventId\":\"evt-1\"");
        verifyNoInteractions(deadLetter);
    }

    @Test
    void onMessage_su_kien_da_xu_ly_thi_bo_qua_hoan_toan() {
        when(auditLogRepository.existsById("evt-1")).thenReturn(true);

        listener.onMessage(consumerRecord(payload("evt-1", "FPT", "PLAN", "42")));

        verify(tableLogRepository, never()).save(any(TableLog.class));
        verifyNoInteractions(columnLogRepository, deadLetter);
        verify(auditLogRepository, never()).insert(any(AuditLog.class));
    }

    @Test
    void onMessage_eventId_trung_cua_ung_dung_khac_thi_chuyen_DLQ_chu_khong_bo_qua() {
        // evt-1 đã ghi bởi FPT; app ngoài QLVB2 (đang dùng) lại sinh trùng id -> không được coi là "gửi lại"
        when(appRegistry.check("QLVB2")).thenReturn(Verdict.ACTIVE);
        when(auditLogRepository.existsById("evt-1")).thenReturn(true);
        ConsumerRecord<String, String> r = consumerRecord(payload("evt-1", "QLVB2", "VB", "1"));

        listener.onMessage(r);

        verify(deadLetter).publish(r, "eventId-conflict: stored-appCode=FPT");
        verify(tableLogRepository, never()).save(any(TableLog.class));
    }

    @Test
    void onMessage_DLQ_khong_nhan_thi_nem_de_container_giao_lai_khong_commit() {
        when(deadLetter.publish(any(), anyString())).thenReturn(false);
        ConsumerRecord<String, String> r = consumerRecord(payload("evt-9", "LA", "PLAN", "42"));

        // nuốt lỗi ở đây = commit offset = bản tin chỉ còn trong 1 dòng log ERROR
        assertThatThrownBy(() -> listener.onMessage(r))
                .isInstanceOf(AuditEventKafkaListener.DeadLetterUnavailableException.class);
    }

    @Test
    void onMessage_gui_lai_cung_eventId_khong_sinh_them_ban_ghi() {
        when(auditLogRepository.existsById("evt-1")).thenReturn(false);
        listener.onMessage(consumerRecord(payload("evt-1", "FPT", "PLAN", "42")));

        // lần 2: Kafka giao lại sau khi consumer restart -> bỏ qua ở chốt existsById
        when(auditLogRepository.existsById("evt-1")).thenReturn(true);
        listener.onMessage(consumerRecord(payload("evt-1", "FPT", "PLAN", "42")));

        verify(tableLogRepository).save(any(TableLog.class));
        verify(columnLogRepository).saveAll(any());
        verify(auditLogRepository).insert(any(AuditLog.class));
    }

    @Test
    void onMessage_hai_consumer_cung_ghi_thi_DuplicateKey_khong_lam_hong_gi() {
        when(auditLogRepository.existsById("evt-1")).thenReturn(false);
        when(auditLogRepository.insert(any(AuditLog.class)))
                .thenThrow(new DuplicateKeyException("evt-1 đã tồn tại"));

        assertThatCode(() -> listener.onMessage(consumerRecord(payload("evt-1", "FPT", "PLAN", "42"))))
                .doesNotThrowAnyException();
        verifyNoInteractions(deadLetter);
    }

    @Test
    void onMessage_loi_Mongo_thi_chuyen_DLQ_chu_khong_nem_de_container_bo() {
        when(auditLogRepository.existsById("evt-1")).thenReturn(false);
        when(tableLogRepository.save(any(TableLog.class)))
                .thenThrow(new DataAccessResourceFailureException("mongo down"));
        ConsumerRecord<String, String> r = consumerRecord(payload("evt-1", "FPT", "PLAN", "42"));

        // Trước 16/10 ném ra cho container retry rồi BỎ -> mất vết. Nay DLQ giữ lại để phát lại.
        assertThatCode(() -> listener.onMessage(r)).doesNotThrowAnyException();
        verify(deadLetter).publish(eq(r), startsWith("processing-error: DataAccessResourceFailureException"));
    }

    @Test
    void onMessage_json_hong_thi_chuyen_DLQ() {
        ConsumerRecord<String, String> r = consumerRecord("{ khong phai json }");

        assertThatCode(() -> listener.onMessage(r)).doesNotThrowAnyException();

        verify(deadLetter).publish(eq(r), startsWith("malformed-json"));
        verifyNoInteractions(auditLogRepository, tableLogRepository, columnLogRepository);
    }

    @Test
    void onMessage_payload_rong_hoac_null_thi_chuyen_DLQ() {
        ConsumerRecord<String, String> nullPayload = consumerRecord(null);
        ConsumerRecord<String, String> blank = consumerRecord("   ");
        listener.onMessage(nullPayload);
        listener.onMessage(blank);

        verify(deadLetter).publish(nullPayload, "empty-payload");
        verify(deadLetter).publish(blank, "empty-payload");
        verifyNoInteractions(auditLogRepository, tableLogRepository, columnLogRepository);
    }

    @Test
    void onMessage_thieu_eventId_thi_chuyen_DLQ_vi_khong_chong_trung_duoc() {
        ConsumerRecord<String, String> r = consumerRecord("""
                {"schemaVersion":2,"appCode":"FPT","serviceName":"import-service","action":"UPDATE",
                 "tableName":"PLAN","rowid":"42","listField":[]}""");

        listener.onMessage(r);

        verify(deadLetter).publish(r, "missing-eventId");
        verifyNoInteractions(tableLogRepository, columnLogRepository);
    }

    /** appCode thiếu / không khai / đang ngừng ⇒ DLQ với lý do tương ứng (appCode rỗng trong CSV = null). */
    @ParameterizedTest(name = "eventId={0}, appCode={1} -> {2}")
    @CsvSource({
            "evt-2,,missing-appCode",
            "evt-3,LA,'unknown-appCode: LA'",
            "evt-4,QLVB,'inactive-appCode: QLVB'"
    })
    void onMessage_appCode_khong_hop_le_thi_chuyen_DLQ(String eventId, String appCode, String reason) {
        ConsumerRecord<String, String> r = consumerRecord(payload(eventId, appCode, "PLAN", "42"));

        listener.onMessage(r);

        verify(deadLetter).publish(r, reason);
        verifyNoInteractions(tableLogRepository, columnLogRepository);
    }

    @Test
    void onMessage_action_la_hoac_thieu_bang_dong_thi_chuyen_DLQ() {
        ConsumerRecord<String, String> badAction = consumerRecord(payload("evt-5", "FPT", "PLAN", "42")
                .replace("\"UPDATE\"", "\"upsert\""));
        ConsumerRecord<String, String> noTable = consumerRecord(payload("evt-6", "FPT", "", "42"));
        ConsumerRecord<String, String> noRow = consumerRecord(payload("evt-7", "FPT", "PLAN", " "));

        listener.onMessage(badAction);
        listener.onMessage(noTable);
        listener.onMessage(noRow);

        verify(deadLetter).publish(badAction, "invalid-action: upsert");
        verify(deadLetter).publish(noTable, "missing-tableName");
        verify(deadLetter).publish(noRow, "missing-rowid");
        verifyNoInteractions(tableLogRepository, columnLogRepository);
    }

    @Test
    void onMessage_khong_co_field_thay_doi_thi_van_ghi_table_log() {
        when(auditLogRepository.existsById("evt-empty")).thenReturn(false);
        String json = """
                {"eventId":"evt-empty","schemaVersion":2,"appCode":"FPT","serviceName":"admin-service",
                 "actionDatetime":"2026-08-11T14:52:43","userId":"hanx4","action":"DELETE",
                 "tableName":"POLICY","rowid":"9","listField":[]}""";

        listener.onMessage(consumerRecord(json));

        verify(tableLogRepository).save(any(TableLog.class));
        verify(columnLogRepository, never()).saveAll(any());
        verify(auditLogRepository).insert(any(AuditLog.class));
    }

    @Test
    void onMessage_json_co_field_la_thi_bo_qua_field_do_chu_khong_chet() {
        when(auditLogRepository.existsById("evt-fwd")).thenReturn(false);
        // Giả lập bản tin của phiên bản schema mới hơn có thêm trường lạ
        String json = """
                {"eventId":"evt-fwd","schemaVersion":2,"appCode":"FPT","serviceName":"import-service",
                 "actionDatetime":"2026-08-11T14:52:43","userId":"hanx4","action":"INSERT",
                 "tableName":"PLAN","rowid":"1","truongMoiChuaBiet":"gi do","listField":[]}""";

        assertThatCode(() -> listener.onMessage(consumerRecord(json))).doesNotThrowAnyException();
        verify(auditLogRepository).insert(any(AuditLog.class));
        verify(deadLetter, never()).publish(any(), anyString());
    }

    private static ConsumerRecord<String, String> consumerRecord(String value) {
        return new ConsumerRecord<>("dtnn.audit.entity-change", 0, 7L, "PLAN#42", value);
    }

    /** Bản tin mẫu: UPDATE 2 cột, cột thứ 2 có giá trị cũ null. {@code appCode} null = bỏ hẳn trường. */
    private String payload(String eventId, String appCode, String table, String rowid) {
        String app = appCode == null ? "" : "\"appCode\":\"" + appCode + "\",";
        return """
                {"eventId":"%s","schemaVersion":2,%s"serviceName":"import-service",
                 "actionDatetime":"%s","userId":"hanx4","ipAddress":"10.15.24.1",
                 "uriPath":"/api/plan/update","action":"UPDATE","tableName":"%s","rowid":"%s",
                 "listField":[
                   {"fieldName":"APPROVAL_STATUS","fieldValue":"DRAFT","newFieldValue":"APPROVED"},
                   {"fieldName":"NOTE","fieldValue":null,"newFieldValue":"ghi chu"}]}"""
                .formatted(eventId, app, LocalDateTime.of(2026, 8, 11, 14, 52, 43), table, rowid);
    }
}
