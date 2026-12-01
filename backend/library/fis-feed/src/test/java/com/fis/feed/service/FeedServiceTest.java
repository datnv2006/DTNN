package com.fis.feed.service;

import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedChange;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Gom theo transaction, hoãn tới afterCommit, rollback không đẩy, xoá cứng ⇒ da_xoa. */
class FeedServiceTest {

    private final FeedConfigCache cache = mock(FeedConfigCache.class);
    private final FeedRecordReader reader = mock(FeedRecordReader.class);
    private final FeedPublisher publisher = mock(FeedPublisher.class);
    private final FeedRecordBuilder builder = new FeedRecordBuilder();
    private final FeedProperties properties = new FeedProperties();
    private final FeedSourceMetadata metadata = mock(FeedSourceMetadata.class);
    private FeedService service;
    private FeedDefinition def;

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
        def = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pl28_phieu_nhap_kho", "QLHDT", "1.0", "main",
                "dtnn.dwh.pl28_phieu_nhap_kho", true,
                List.of(new FeedFieldDef(1L, null, "soPhieu", "so_phieu", "MAIN", 1)));
        when(cache.hasKind(FeedKind.DOC)).thenReturn(true);
        when(cache.forKind(FeedKind.DOC)).thenReturn(List.of(def));
        when(cache.forKind(FeedKind.REPORT)).thenReturn(List.of());
        when(cache.forKind(FeedKind.TABLE)).thenReturn(List.of());
        when(reader.read(eq(def), anyList())).thenAnswer(inv -> ((List<String>) inv.getArgument(1)).stream()
                .map(k -> new SourceRecord(k, false, "DaDuyet", null, Map.of("soPhieu", "PNK-" + k), Map.of())).toList());
        when(publisher.publish(any(), any(), any())).thenReturn(true);
        // executor chạy đồng bộ để test xác định
        service = new FeedService(properties, cache, reader, builder, publisher, Runnable::run, metadata);
    }

    @AfterEach
    void cleanup() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private void commit() {
        List<TransactionSynchronization> syncs = List.copyOf(TransactionSynchronizationManager.getSynchronizations());
        syncs.forEach(TransactionSynchronization::afterCommit);
        syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
    }

    private void rollback() {
        List<TransactionSynchronization> syncs = List.copyOf(TransactionSynchronizationManager.getSynchronizations());
        syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
    }

    @Test
    void rollbackKhongDay() {
        TransactionSynchronizationManager.initSynchronization();
        service.publish(FeedKind.DOC, List.of(1L));
        rollback();

        verify(reader, never()).read(any(), anyList());
        verify(publisher, never()).publish(any(), any(), any());
    }

    @Test
    void khongDayTruocKhiCommit() {
        TransactionSynchronizationManager.initSynchronization();
        service.publish(FeedKind.DOC, List.of(1L));

        verify(publisher, never()).publish(any(), any(), any());
        commit();
        verify(publisher, times(1)).publish(eq(def), eq("1"), any());
    }

    @Test
    void motTransactionSuaMotChungTuNhieuDocAttrChiMotLanPublish() {
        TransactionSynchronizationManager.initSynchronization();
        // listener bắn mỗi dòng DOC_ATTR một FeedChange cùng khoá
        for (int i = 0; i < 7; i++) {
            service.enqueue(List.of(new FeedChange(FeedKind.DOC, null, "42", false)));
        }
        commit();

        verify(reader, times(1)).read(def, List.of("42"));
        verify(publisher, times(1)).publish(eq(def), eq("42"), any());
    }

    @Test
    void khongCoTransactionThiDayNgay() {
        service.publish(FeedKind.DOC, List.of(3L, 4L));

        verify(publisher, times(1)).publish(eq(def), eq("3"), any());
        verify(publisher, times(1)).publish(eq(def), eq("4"), any());
    }

    @Test
    void tatCoThiKhongLamGi() {
        properties.setEnabled(false);
        service.publish(FeedKind.DOC, List.of(1L));

        verify(reader, never()).read(any(), anyList());
        verify(publisher, never()).publish(any(), any(), any());
    }

    @Test
    void khongCoCauHinhThiBoQuaSom() {
        when(cache.hasKind(FeedKind.DOC)).thenReturn(false);
        service.publish(FeedKind.DOC, List.of(1L));

        verify(reader, never()).read(any(), anyList());
    }

    @Test
    void xoaCungKhoaKhongConONguonThanhDaXoa() {
        when(reader.read(eq(def), anyList())).thenReturn(List.of());
        service.enqueue(List.of(new FeedChange(FeedKind.DOC, "PNK", "9", true)));

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<Map<String, Object>> cap = org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(publisher).publish(eq(def), eq("9"), cap.capture());
        assertThat(cap.getValue()).containsEntry("da_xoa", true).containsEntry("khoa_nguon", "9")
                .doesNotContainKey("du_lieu");
    }

    @Test
    void xoaLoaiChungTuKhacKhongBaoChoCauHinhNay() {
        service.enqueue(List.of(new FeedChange(FeedKind.DOC, "PXK", "9", true)));

        verify(publisher, never()).publish(any(), any(), any());
    }

    @Test
    void loiDocNguonKhongNemRaNghiepVu() {
        when(reader.read(eq(def), anyList())).thenThrow(new IllegalStateException("db chết"));

        service.enqueue(List.of(new FeedChange(FeedKind.DOC, null, "1", false)));

        verify(publisher, never()).publish(any(), any(), any());
    }

    @Test
    void publishKeysChiaLoQuaTranIn() {
        List<String> keys = new java.util.ArrayList<>();
        for (int i = 1; i <= 1200; i++) {
            keys.add(String.valueOf(i));
        }
        int sent = service.publishKeys(def, keys, Set.of());

        assertThat(sent).isEqualTo(1200);
        verify(reader, times(3)).read(eq(def), anyList()); // 500 + 500 + 200
    }

    @Test
    void cauHinhSaiTrongNapLanDauDuocNem() {
        when(reader.read(eq(def), anyList())).thenThrow(new com.fis.feed.model.FeedConfigException("x"));

        assertThatThrownBy(() -> service.publishKeys(def, List.of("1"), Set.of()))
                .isInstanceOf(com.fis.feed.model.FeedConfigException.class);
    }
}
