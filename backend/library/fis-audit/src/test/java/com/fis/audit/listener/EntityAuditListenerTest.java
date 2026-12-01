package com.fis.audit.listener;

import com.fis.audit.publisher.AuditEventPublisher;
import com.fis.audit.service.AuditToggleService;
import com.fis.common.model.audit.AuditEventMessage;
import com.fis.common.model.audit.AuditFieldChange;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.metamodel.mapping.AttributeMapping;
import org.hibernate.metamodel.mapping.SelectableMapping;
import org.hibernate.persister.entity.AbstractEntityPersister;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.type.Type;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * Unit test cho {@link EntityAuditListener}.
 *
 * <p>Trọng tâm là những luật mà hỏng thì không có gì báo: rollback vẫn phát sự kiện, UPDATE ghi cả
 * cột không đổi, lỗi ghi vết làm vỡ transaction nghiệp vụ.</p>
 *
 * <p>{@code auditExecutor} được thay bằng executor chạy ngay trên luồng gọi để test không phải chờ.</p>
 *
 * @since 11/08/2026
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EntityAuditListenerTest {

    @Mock
    private AuditToggleService toggle;
    @Mock
    private AuditEventPublisher publisher;
    @Mock
    private EntityPersister persister;

    /** Chạy đồng bộ trên luồng gọi — bỏ yếu tố bất đồng bộ khỏi phạm vi test. */
    private final Executor directExecutor = Runnable::run;

    private EntityAuditListener listener;

    @Entity
    @Table(name = "PLAN")
    static class Plan {
    }

    /** Entity không khai @Table -> tên bảng lấy theo simpleName. */
    @Entity
    static class NoTableEntity {
    }

    @BeforeEach
    void setUp() {
        listener = new EntityAuditListener(toggle, publisher, directExecutor, "import-service", "FPT");
        when(toggle.isOn(anyString(), anyString())).thenReturn(true);
        mockProperties(
                new String[]{"approvalStatus", "note", "createdBy"},
                new boolean[]{false, false, false});
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void update_chi_ghi_cot_thuc_su_thay_doi() {
        Object[] oldState = {"DRAFT", "cu", "hanx4"};
        Object[] newState = {"APPROVED", "cu", "hanx4"}; // chỉ approvalStatus đổi

        listener.onPostUpdate(updateEvent(new Plan(), 42L, oldState, newState));

        AuditEventMessage event = capturePublished();
        assertThat(event.getAction()).isEqualTo(AuditEventMessage.ACTION_UPDATE);
        assertThat(event.getListField()).hasSize(1);
        AuditFieldChange change = event.getListField().get(0);
        assertThat(change.getFieldName()).isEqualTo("APPROVAL_STATUS");
        assertThat(change.getFieldValue()).isEqualTo("DRAFT");
        assertThat(change.getNewFieldValue()).isEqualTo("APPROVED");
    }

    @Test
    void insert_ghi_moi_cot_voi_gia_tri_cu_null() {
        listener.onPostInsert(insertEvent(new Plan(), 7L, new Object[]{"DRAFT", "ghi chu", "hanx4"}));

        AuditEventMessage event = capturePublished();
        assertThat(event.getAction()).isEqualTo(AuditEventMessage.ACTION_INSERT);
        assertThat(event.getListField()).hasSize(3);
        assertThat(event.getListField()).allSatisfy(f -> assertThat(f.getFieldValue()).isNull());
        assertThat(event.getListField().get(0).getNewFieldValue()).isEqualTo("DRAFT");
    }

    @Test
    void delete_ghi_moi_cot_voi_gia_tri_moi_null() {
        listener.onPostDelete(deleteEvent(new Plan(), 7L, new Object[]{"DRAFT", "ghi chu", "hanx4"}));

        AuditEventMessage event = capturePublished();
        assertThat(event.getAction()).isEqualTo(AuditEventMessage.ACTION_DELETE);
        assertThat(event.getListField()).hasSize(3);
        assertThat(event.getListField()).allSatisfy(f -> assertThat(f.getNewFieldValue()).isNull());
    }

    @Test
    void bo_qua_association_va_collection() {
        mockProperties(
                new String[]{"approvalStatus", "warehouse", "details"},
                new boolean[]{false, true, false},
                new boolean[]{false, false, true});

        listener.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"DRAFT", new Object(), List.of()}));

        AuditEventMessage event = capturePublished();
        assertThat(event.getListField()).extracting(AuditFieldChange::getFieldName)
                .containsExactly("APPROVAL_STATUS");
    }

    @Test
    void event_mang_du_metadata_de_he_thong_log_tap_trung_dung_duoc() {
        listener.onPostInsert(insertEvent(new Plan(), 42L, new Object[]{"DRAFT", null, "hanx4"}));

        AuditEventMessage event = capturePublished();
        assertThat(event.getEventId()).isNotBlank();
        assertThat(event.getSchemaVersion()).isEqualTo(AuditEventMessage.CURRENT_SCHEMA_VERSION);
        assertThat(event.getServiceName()).isEqualTo("import-service");
        assertThat(event.getAppCode()).as("mọi service nội bộ gắn chung mã audit.app-code").isEqualTo("FPT");
        assertThat(event.getTableName()).isEqualTo("PLAN");
        assertThat(event.getRowid()).isEqualTo("42");
        assertThat(event.partitionKey()).isEqualTo("PLAN#42");
        assertThat(event.getActionDatetime()).isNotNull();
    }

    @Test
    void moi_su_kien_co_eventId_rieng() {
        listener.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"A", null, null}));
        listener.onPostInsert(insertEvent(new Plan(), 2L, new Object[]{"B", null, null}));

        ArgumentCaptor<List<AuditEventMessage>> captor = listCaptor();
        verify(publisher, times(2)).publish(captor.capture());
        String first = captor.getAllValues().get(0).get(0).getEventId();
        String second = captor.getAllValues().get(1).get(0).getEventId();
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void entity_khong_khai_Table_thi_lay_ten_class_dang_snake_hoa() {
        listener.onPostInsert(insertEvent(new NoTableEntity(), 5L, new Object[]{"A", null, null}));

        assertThat(capturePublished().getTableName()).isEqualTo("NO_TABLE_ENTITY");
    }

    @Test
    void fieldName_la_ten_cot_DB_viet_hoa_khong_phai_ten_thuoc_tinh() {
        // @Column(name = "appr_status") -> Oracle lưu APPR_STATUS
        mockColumn("approvalStatus", "appr_status", false);

        listener.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"DRAFT", null, null}));

        assertThat(capturePublished().getListField()).extracting(AuditFieldChange::getFieldName)
                .containsExactly("APPR_STATUS", "NOTE", "CREATED_BY");
    }

    @Test
    void bo_qua_thuoc_tinh_Formula_vi_khong_phai_cot_DB() {
        mockColumn("note", "(select 1 from dual)", true);

        listener.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"DRAFT", "x", "hanx4"}));

        assertThat(capturePublished().getListField()).extracting(AuditFieldChange::getFieldName)
                .containsExactly("APPROVAL_STATUS", "CREATED_BY");
    }

    @Test
    void tableName_lay_ten_bang_vat_ly_cua_persister_bo_schema_va_nhay() {
        String[] names = persister.getPropertyNames();
        Type[] types = persister.getPropertyTypes();
        AbstractEntityPersister aep = mock(AbstractEntityPersister.class);
        when(aep.getPropertyNames()).thenReturn(names);
        when(aep.getPropertyTypes()).thenReturn(types);
        when(aep.getTableName()).thenReturn("dtnn_business.\"thread_app\"");
        PostInsertEvent e = insertEvent(new Plan(), 9L, new Object[]{"A", null, null});
        when(e.getPersister()).thenReturn(aep);

        listener.onPostInsert(e);

        assertThat(capturePublished().getTableName()).isEqualTo("THREAD_APP");
    }

    @Test
    void toggle_tat_thi_khong_phat_gi() {
        when(toggle.isOn(anyString(), anyString())).thenReturn(false);

        listener.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"DRAFT", null, null}));

        verifyNoInteractions(publisher);
    }

    @Test
    void bang_AuditConfig_khong_tu_ghi_log_ve_chinh_no() {
        listener.onPostInsert(insertEvent(new AuditConfig(), 1L, new Object[]{"Y", null, null}));

        verifyNoInteractions(publisher);
    }

    @Test
    void trong_transaction_thi_gom_lai_va_chi_phat_sau_commit() {
        TransactionSynchronizationManager.initSynchronization();

        listener.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"A", null, null}));
        listener.onPostUpdate(updateEvent(new Plan(), 2L,
                new Object[]{"A", null, null}, new Object[]{"B", null, null}));

        // chưa commit -> chưa phát gì
        verifyNoInteractions(publisher);

        fireAfterCommit();

        // commit xong -> gom cả 2 sự kiện phát một lượt
        ArgumentCaptor<List<AuditEventMessage>> captor = listCaptor();
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
    }

    @Test
    void rollback_thi_khong_phat_su_kien_nao() {
        TransactionSynchronizationManager.initSynchronization();

        listener.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"A", null, null}));

        // rollback: afterCompletion chạy, afterCommit KHÔNG chạy
        for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
            s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }

        verify(publisher, never()).publish(any());
    }

    @Test
    void loi_khi_dung_su_kien_khong_lam_vo_transaction_nghiep_vu() {
        // persister ném lỗi -> capture() phải nuốt, nghiệp vụ đã ghi DB xong không được rollback vì log
        when(persister.getPropertyNames()).thenThrow(new IllegalStateException("persister hỏng"));

        assertThatCode(() -> listener.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"A"})))
                .doesNotThrowAnyException();
        verifyNoInteractions(publisher);
    }

    @Test
    void executor_tu_choi_cung_khong_lam_vo_transaction_nghiep_vu() {
        Executor rejecting = task -> {
            throw new java.util.concurrent.RejectedExecutionException("hàng đợi đầy");
        };
        EntityAuditListener l = new EntityAuditListener(toggle, publisher, rejecting, "import-service", "FPT");

        assertThatCode(() -> l.onPostInsert(insertEvent(new Plan(), 1L, new Object[]{"A", null, null})))
                .doesNotThrowAnyException();
    }

    // region Helpers

    /** Entity trùng tên với bảng hạ tầng audit — dùng để kiểm tra danh sách EXCLUDED. */
    @Entity
    static class AuditConfig {
    }

    private void mockProperties(String[] names, boolean[] association) {
        mockProperties(names, association, new boolean[names.length]);
    }

    private void mockProperties(String[] names, boolean[] association, boolean[] collection) {
        Type[] types = new Type[names.length];
        for (int i = 0; i < names.length; i++) {
            Type t = mock(Type.class);
            when(t.isAssociationType()).thenReturn(association[i]);
            when(t.isCollectionType()).thenReturn(collection[i]);
            types[i] = t;
        }
        when(persister.getPropertyNames()).thenReturn(names);
        when(persister.getPropertyTypes()).thenReturn(types);
    }

    /** Khai mapping cột vật lý cho một thuộc tính (thuộc tính không khai thì persister trả null). */
    private void mockColumn(String property, String selectionExpression, boolean formula) {
        AttributeMapping mapping = mock(AttributeMapping.class, withSettings().extraInterfaces(SelectableMapping.class));
        when(((SelectableMapping) mapping).getSelectionExpression()).thenReturn(selectionExpression);
        when(((SelectableMapping) mapping).isFormula()).thenReturn(formula);
        when(persister.findAttributeMapping(property)).thenReturn(mapping);
    }

    private PostInsertEvent insertEvent(Object entity, Object id, Object[] state) {
        PostInsertEvent e = mock(PostInsertEvent.class);
        when(e.getPersister()).thenReturn(persister);
        when(e.getEntity()).thenReturn(entity);
        when(e.getId()).thenReturn(id);
        when(e.getState()).thenReturn(state);
        return e;
    }

    private PostUpdateEvent updateEvent(Object entity, Object id, Object[] oldState, Object[] newState) {
        PostUpdateEvent e = mock(PostUpdateEvent.class);
        when(e.getPersister()).thenReturn(persister);
        when(e.getEntity()).thenReturn(entity);
        when(e.getId()).thenReturn(id);
        when(e.getOldState()).thenReturn(oldState);
        when(e.getState()).thenReturn(newState);
        return e;
    }

    private PostDeleteEvent deleteEvent(Object entity, Object id, Object[] deletedState) {
        PostDeleteEvent e = mock(PostDeleteEvent.class);
        when(e.getPersister()).thenReturn(persister);
        when(e.getEntity()).thenReturn(entity);
        when(e.getId()).thenReturn(id);
        when(e.getDeletedState()).thenReturn(deletedState);
        return e;
    }

    private void fireAfterCommit() {
        for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
            s.afterCommit();
        }
    }

    private AuditEventMessage capturePublished() {
        ArgumentCaptor<List<AuditEventMessage>> captor = listCaptor();
        verify(publisher).publish(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        return captor.getValue().get(0);
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<List<AuditEventMessage>> listCaptor() {
        return ArgumentCaptor.forClass((Class<List<AuditEventMessage>>) (Class<?>) List.class);
    }

    // endregion
}
