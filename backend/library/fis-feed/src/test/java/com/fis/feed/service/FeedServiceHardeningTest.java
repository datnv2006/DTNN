package com.fis.feed.service;

import com.fis.feed.config.FeedBeansConfig;
import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedChange;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** C3 (gom theo từng transaction), A1 (executor không CallerRuns), C5 (xoá cứng REPORT chỉ tới đúng cấu hình). */
class FeedServiceHardeningTest {

    private final FeedConfigCache cache = mock(FeedConfigCache.class);
    private final FeedRecordReader reader = mock(FeedRecordReader.class);
    private final FeedPublisher publisher = mock(FeedPublisher.class);
    private final FeedSourceMetadata metadata = mock(FeedSourceMetadata.class);
    private final FeedProperties properties = new FeedProperties();
    private FeedDefinition doc;

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
        doc = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pnk", "QLHDT", "1.0", "dwh", "dtnn.dwh.pnk",
                true, List.of());
        when(cache.hasKind(FeedKind.DOC)).thenReturn(true);
        when(cache.hasKind(FeedKind.REPORT)).thenReturn(true);
        when(cache.forKind(FeedKind.DOC)).thenReturn(List.of(doc));
        when(cache.forKind(FeedKind.TABLE)).thenReturn(List.of());
        when(cache.forKind(FeedKind.REPORT)).thenReturn(List.of());
        when(reader.read(any(), anyList())).thenAnswer(inv -> ((List<String>) inv.getArgument(1)).stream()
                .map(k -> new SourceRecord(k, false, null, null, Map.of(), Map.of())).toList());
        when(publisher.publish(any(), any(), any())).thenReturn(true);
    }

    @AfterEach
    void cleanup() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private FeedService service(java.util.concurrent.Executor executor) {
        return new FeedService(properties, cache, reader, new FeedRecordBuilder(), publisher, executor, metadata);
    }

    // ---------------------------------------------------------------- C3

    @Test
    void c3RequiresNewCommitDayPhanCuaNoDuNgoaiRollback() {
        FeedService service = service(Runnable::run);

        // tx NGOÀI
        TransactionSynchronizationManager.initSynchronization();
        service.enqueue(List.of(new FeedChange(FeedKind.DOC, null, "OUTER", false)));
        List<TransactionSynchronization> outer = new ArrayList<>(TransactionSynchronizationManager.getSynchronizations());

        // REQUIRES_NEW: Spring suspend synchronization của tx ngoài rồi khởi tạo cái mới
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();
        service.enqueue(List.of(new FeedChange(FeedKind.DOC, null, "INNER", false)));
        List<TransactionSynchronization> inner = new ArrayList<>(TransactionSynchronizationManager.getSynchronizations());
        inner.forEach(TransactionSynchronization::afterCommit); // tx trong COMMIT
        inner.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        TransactionSynchronizationManager.clearSynchronization();

        // resume tx ngoài rồi ROLLBACK
        TransactionSynchronizationManager.initSynchronization();
        outer.forEach(TransactionSynchronizationManager::registerSynchronization);
        outer.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(publisher, times(1)).publish(eq(doc), eq("INNER"), any()); // phần tx trong KHÔNG mất
        verify(publisher, never()).publish(eq(doc), eq("OUTER"), any());   // phần tx ngoài rollback KHÔNG đi
    }

    @Test
    void c3HaiTransactionLienTiepTrenCungLuongKhongTronNhau() {
        FeedService service = service(Runnable::run);

        TransactionSynchronizationManager.initSynchronization();
        service.enqueue(List.of(new FeedChange(FeedKind.DOC, null, "A", false)));
        List.copyOf(TransactionSynchronizationManager.getSynchronizations()).forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        TransactionSynchronizationManager.clearSynchronization();

        TransactionSynchronizationManager.initSynchronization();
        service.enqueue(List.of(new FeedChange(FeedKind.DOC, null, "B", false)));
        List<TransactionSynchronization> second = List.copyOf(TransactionSynchronizationManager.getSynchronizations());
        second.forEach(TransactionSynchronization::afterCommit);

        verify(publisher, never()).publish(eq(doc), eq("A"), any()); // rollback trước đó không rò sang tx sau
        verify(publisher, times(1)).publish(eq(doc), eq("B"), any());
    }

    @Test
    void c3MotTransactionNhieuLanEnqueueChiDangKyMotSynchronization() {
        FeedService service = service(Runnable::run);
        TransactionSynchronizationManager.initSynchronization();
        for (int i = 0; i < 5; i++) {
            service.enqueue(List.of(new FeedChange(FeedKind.DOC, null, "K", false)));
        }

        assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);
    }

    // ---------------------------------------------------------------- A1

    @Test
    void a1ExecutorKhongDungCallerRuns() {
        ThreadPoolTaskExecutor executor = new FeedBeansConfig().feedTaskExecutor(properties);
        try {
            assertThat(executor.getThreadPoolExecutor().getRejectedExecutionHandler())
                    .isInstanceOf(ThreadPoolExecutor.AbortPolicy.class)
                    .isNotInstanceOf(ThreadPoolExecutor.CallerRunsPolicy.class);
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void a1HangDoiDayKhongChayTrenLuongGoiVaGhiKhoaBiBo() {
        AtomicReference<Thread> ranOn = new AtomicReference<>();
        when(reader.read(any(), anyList())).thenAnswer(inv -> {
            ranOn.set(Thread.currentThread());
            return List.of();
        });
        FeedService service = service(r -> {
            throw new RejectedExecutionException("queue full");
        });

        service.publish(FeedKind.DOC, List.of(1L, 2L)); // không có transaction => submit ngay

        assertThat(ranOn.get()).isNull();                       // feed KHÔNG chạy trên luồng gọi
        verify(reader, never()).read(any(), anyList());
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<java.util.Collection<FeedChange>> cap = org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
        verify(publisher).fallbackDropped(cap.capture());
        assertThat(cap.getValue()).extracting(FeedChange::key).containsExactlyInAnyOrder("1", "2");
    }

    @Test
    void a1ExecutorThatDayVaKafkaKetKhongChanLuongGoi() throws Exception {
        properties.getExecutor().setCorePoolSize(1);
        properties.getExecutor().setMaxPoolSize(1);
        properties.getExecutor().setQueueCapacity(1);
        ThreadPoolTaskExecutor executor = new FeedBeansConfig().feedTaskExecutor(properties);
        java.util.concurrent.CountDownLatch stuck = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        // Kafka "sập": task feed đầu tiên kẹt mãi trong send() => luồng feed chiếm, hàng đợi 1 chỗ cũng đầy
        when(reader.read(any(), anyList())).thenAnswer(inv -> {
            started.countDown();
            stuck.await();
            return List.of();
        });
        try {
            FeedService service = service(executor);
            service.publish(FeedKind.DOC, List.of(1L));   // chiếm luồng feed
            assertThat(started.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            service.publish(FeedKind.DOC, List.of(2L));   // vào hàng đợi (đầy)

            long t0 = System.nanoTime();
            service.publish(FeedKind.DOC, List.of(3L));   // hàng đợi đầy => KHÔNG chặn, KHÔNG chạy trên luồng gọi
            long ms = (System.nanoTime() - t0) / 1_000_000;

            assertThat(ms).isLessThan(500);
            @SuppressWarnings("unchecked")
            org.mockito.ArgumentCaptor<java.util.Collection<FeedChange>> cap = org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
            verify(publisher).fallbackDropped(cap.capture());
            assertThat(cap.getValue()).extracting(FeedChange::key).containsExactly("3");
        } finally {
            stuck.countDown();
            executor.shutdown();
        }
    }

    // ---------------------------------------------------------------- C5

    private FeedDefinition report(long id, String code) {
        return new FeedDefinition(id, FeedKind.REPORT, code, null, List.of(), "bc_" + code.toLowerCase(), "KTBQ", "1.0",
                "dwh", "dtnn.dwh.bc_" + code.toLowerCase(), true, List.of());
    }

    @Test
    void c5XoaCungReportInstanceChiDayToiCauHinhCungReportConfig() {
        FeedDefinition bc01 = report(11, "BC01");
        FeedDefinition bc02 = report(12, "BC02");
        when(cache.forKind(FeedKind.REPORT)).thenReturn(List.of(bc01, bc02));
        when(cache.reportCodeById(7L)).thenReturn(Optional.of("BC01"));
        when(reader.read(any(), anyList())).thenReturn(List.of());
        FeedService service = service(Runnable::run);

        service.enqueue(List.of(new FeedChange(FeedKind.REPORT, "#7", "500", true)));

        verify(publisher).publish(eq(bc01), eq("500"), any());
        verify(publisher, never()).publish(eq(bc02), any(), any());
        org.mockito.Mockito.verifyNoInteractions(metadata); // N5: tra mã báo cáo từ cache, không SQL mỗi thay đổi
    }

    @Test
    void c5KhongTraDuocMaBaoCaoThiKhongDayChoAi() {
        FeedDefinition bc01 = report(11, "BC01");
        when(cache.forKind(FeedKind.REPORT)).thenReturn(List.of(bc01));
        when(cache.reportCodeById(99L)).thenReturn(Optional.empty());
        when(reader.read(any(), anyList())).thenReturn(List.of());
        FeedService service = service(Runnable::run);

        service.enqueue(List.of(new FeedChange(FeedKind.REPORT, "#99", "500", true)));

        verify(publisher, never()).publish(any(), any(), any());
    }

    @Test
    void c5ThayDoiThuongCuaReportVanDayChoMoiCauHinhReportDocDuocBanGhi() {
        FeedDefinition bc01 = report(11, "BC01");
        when(cache.forKind(FeedKind.REPORT)).thenReturn(List.of(bc01));
        when(reader.read(eq(bc01), anyList())).thenAnswer(inv -> List.of(new SourceRecord("5", false, null, null, Map.of(), Map.of())));
        FeedService service = service(Runnable::run);

        service.enqueue(List.of(new FeedChange(FeedKind.REPORT, null, "5", false)));

        verify(publisher).publish(eq(bc01), eq("5"), any());
        assertThat(Set.of("x")).isNotEmpty();
    }
}
