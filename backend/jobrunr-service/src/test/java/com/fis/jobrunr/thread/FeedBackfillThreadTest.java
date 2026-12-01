package com.fis.jobrunr.thread;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.service.FeedBackfillService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeedBackfillThreadTest {

    private FeedBackfillService service;
    private FeedBackfillThread thread;

    @BeforeEach
    void setUp() {
        service = mock(FeedBackfillService.class);
        thread = new FeedBackfillThread(service, new ObjectMapper());
    }

    @Test
    void chayTungCauHinhVoiBatchSize() {
        thread.setParams(Map.of("feedConfigIds", List.of(1, 2, 2), "batchSize", 200));

        thread.run();

        verify(service).backfill(eq(1L), eq(200), any());
        verify(service).backfill(eq(2L), eq(200), any()); // trùng id chỉ chạy một lần
        verify(service, times(2)).backfill(any(), any(), any());
    }

    @Test
    void batchSizeMacDinhKhiKhongKhai() {
        thread.setParams(Map.of("feedConfigIds", List.of(5)));

        thread.run();

        verify(service).backfill(eq(5L), isNull(), any());
    }

    @Test
    void khoaLaTrongParamsBiBaoLoi() {
        thread.setParams(Map.of("feedConfigIds", List.of(1), "batchsize", 10));

        assertThatThrownBy(thread::run).hasMessageContaining("batchsize");
        verify(service, never()).backfill(any(), any(), any());
    }

    @Test
    void thieuHoacRongFeedConfigIdsBiTuChoi() {
        thread.setParams(Map.of("batchSize", 10));
        assertThatThrownBy(thread::run).isInstanceOf(IllegalArgumentException.class);
        thread.setParams(Map.of("feedConfigIds", List.of()));
        assertThatThrownBy(thread::run).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void batchSizeNgoaiKhoangBiTuChoi() {
        thread.setParams(Map.of("feedConfigIds", List.of(1), "batchSize", 100000));

        assertThatThrownBy(thread::run).hasMessageContaining("batchSize");
        verify(service, never()).backfill(any(), any(), any());
    }

    @Test
    void motCauHinhLoiKhongChanCacCauHinhConLaiNhungJobBaoFail() {
        when(service.backfill(eq(1L), any(), any())).thenThrow(new FeedConfigException("feedConfig.notFound", 1L));

        thread.setParams(Map.of("feedConfigIds", List.of(1, 2)));

        assertThatThrownBy(thread::run).isInstanceOf(IllegalStateException.class).hasMessageContaining("[1]");
        verify(service).backfill(eq(2L), any(), any());
    }

    @Test
    void n2BackfillCoBanTinGuiLoiThiJobFailKhongBaoThanhCong() {
        when(service.backfill(eq(1L), any(), any())).thenThrow(new IllegalStateException("3 bản tin gửi lỗi"));

        thread.setParams(Map.of("feedConfigIds", List.of(1)));

        assertThatThrownBy(thread::run).isInstanceOf(IllegalStateException.class).hasMessageContaining("[1]");
    }
}
